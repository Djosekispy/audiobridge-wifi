#!/usr/bin/env python3
"""
AudioBridge PC Companion — Servidor / Emissor de Áudio do Computador para Android.

Captura o áudio do sistema (loopback) no Windows, Linux ou macOS e transmite
em tempo real (PCM 16-bit, 44100 Hz, Estéreo) pela rede local ou cabo USB.

Modos de utilização:
  1. Modo Servidor (padrão):
     python audiobridge_pc.py
     -> O telemóvel liga-se ao PC em "Receptor > Computador" ou pela aba "Canais".

  2. Modo Directo / Push (recomendado se a Firewall do Windows bloquear a porta 5000):
     python audiobridge_pc.py --connect 192.168.1.45
     -> O PC envia o áudio directamente para o telemóvel em "Receptor > Telemóvel".

Dependências recomendadas:
  - Windows:       pip install pyaudiowpatch numpy   (ou: pip install soundcard numpy)
  - Linux / macOS: pip install soundcard numpy       (ou: pip install sounddevice numpy)
"""

import argparse
import ipaddress
import math
import platform
import queue
import socket
import struct
import threading
import time
from typing import List, Optional

SAMPLE_RATE = 44100
CHANNELS = 2
BLOCK_FRAMES = 882  # ~20 ms por bloco (3528 bytes)
DEFAULT_PORT = 5000
BEACON_PORT = 5001


def obter_ips_locais() -> List[str]:
    """Devolve os endereços IP locais da máquina para facilitar a ligação."""
    ips = []
    try:
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        s.connect(("8.8.8.8", 80))
        ip_principal = s.getsockname()[0]
        s.close()
        if ip_principal and not ip_principal.startswith("127."):
            ips.append(ip_principal)
    except OSError:
        pass

    try:
        hostname_ips = socket.gethostbyname_ex(socket.gethostname())[2]
        for ip in hostname_ips:
            if not ip.startswith("127.") and ip not in ips:
                ips.append(ip)
    except OSError:
        pass

    return ips or ["127.0.0.1"]


class ClienteManager:
    """Gere a lista de telemóveis ligados e distribui os blocos PCM."""

    def __init__(self) -> None:
        self._lock = threading.Lock()
        self._clients: List[queue.Queue[bytes]] = []

    def adicionar_cliente(self) -> queue.Queue[bytes]:
        q: queue.Queue[bytes] = queue.Queue(maxsize=25)
        with self._lock:
            self._clients.append(q)
        return q

    def remover_cliente(self, q: queue.Queue[bytes]) -> None:
        with self._lock:
            if q in self._clients:
                self._clients.remove(q)

    def enviar_para_todos(self, pcm_bytes: bytes) -> None:
        with self._lock:
            clientes = list(self._clients)
        for q in clientes:
            if q.full():
                try:
                    q.get_nowait()  # Descarta o bloco mais antigo para manter latência baixa
                except queue.Empty:
                    pass
            try:
                q.put_nowait(pcm_bytes)
            except queue.Full:
                pass


def tratar_cliente_tcp(conn: socket.socket, addr, manager: ClienteManager) -> None:
    """Envia blocos de áudio PCM em tempo real para um telemóvel ligado."""
    print(f"[+] Telemóvel ligado: {addr[0]}:{addr[1]}")
    fila = manager.adicionar_cliente()
    try:
        conn.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
        while True:
            pcm_data = fila.get()
            conn.sendall(pcm_data)
    except (OSError, BrokenPipeError, ConnectionResetError):
        pass
    finally:
        manager.remover_cliente(fila)
        try:
            conn.close()
        except OSError:
            pass
        print(f"[-] Telemóvel desligado: {addr[0]}:{addr[1]}")


def iniciar_servidor_tcp(port: int, manager: ClienteManager, stop_event: threading.Event) -> None:
    """Aceita ligações TCP de telemóveis AudioBridge (Wi-Fi ou cabo USB via adb)."""
    srv = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    srv.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    srv.bind(("0.0.0.0", port))
    srv.listen(5)
    srv.settimeout(1.0)

    try:
        while not stop_event.is_set():
            try:
                conn, addr = srv.accept()
                t = threading.Thread(
                    target=tratar_cliente_tcp,
                    args=(conn, addr, manager),
                    daemon=True,
                )
                t.start()
            except socket.timeout:
                continue
    finally:
        srv.close()


def iniciar_push_tcp(target_ip: str, port: int, manager: ClienteManager, stop_event: threading.Event) -> None:
    """Liga-se directamente ao telemóvel (ultrapassa bloqueios de Firewall no PC)."""
    while not stop_event.is_set():
        fila = manager.adicionar_cliente()
        sock = None
        try:
            print(f"[i] A ligar ao telemóvel {target_ip}:{port}...")
            sock = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
            sock.settimeout(4.0)
            sock.connect((target_ip, port))
            sock.settimeout(None)
            sock.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
            print(f"[✓] Ligado ao telemóvel {target_ip}:{port}! A transmitir áudio...")

            while not stop_event.is_set():
                try:
                    pcm_data = fila.get(timeout=0.5)
                    sock.sendall(pcm_data)
                except queue.Empty:
                    continue
        except (OSError, BrokenPipeError, ConnectionResetError) as exc:
            if not stop_event.is_set():
                print(f"[!] Ligação a {target_ip}:{port} falhou ({exc}). A tentar novamente em 2s...")
                stop_event.wait(2.0)
        finally:
            manager.remover_cliente(fila)
            if sock is not None:
                try:
                    sock.close()
                except OSError:
                    pass


def iniciar_beacon_descoberta(nome_pc: str, port: int, stop_event: threading.Event, prefix: str = "AUDIOBRIDGE_PC") -> None:
    """Envia pacotes UDP broadcast na porta 5001 por todas as interfaces para aparecer na aba Canais."""
    mensagem = f"{prefix}|{nome_pc}|{port}".encode("utf-8")

    while not stop_event.is_set():
        ips = obter_ips_locais()
        for ip in ips:
            sock = None
            try:
                sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
                sock.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1)
                sock.bind((ip, 0))

                # Envia para broadcast global e broadcast da sub-rede /24
                sock.sendto(mensagem, ("255.255.255.255", BEACON_PORT))
                try:
                    net = ipaddress.IPv4Network(f"{ip}/24", strict=False)
                    sock.sendto(mensagem, (str(net.broadcast_address), BEACON_PORT))
                except ValueError:
                    pass
            except OSError:
                pass
            finally:
                if sock is not None:
                    try:
                        sock.close()
                    except OSError:
                        pass

        stop_event.wait(2.0)


def float32_para_pcm16(frames_f32) -> bytes:
    """Converte áudio float32 [-1.0, 1.0] (mono ou estéreo) para bytes PCM 16-bit estéreo."""
    import numpy as np

    arr = np.asarray(frames_f32, dtype=np.float32)
    if arr.ndim == 1:
        arr = np.column_stack((arr, arr))
    elif arr.shape[1] == 1:
        arr = np.repeat(arr, 2, axis=1)
    elif arr.shape[1] > 2:
        arr = arr[:, :2]

    arr = np.clip(arr, -1.0, 1.0)
    pcm16 = (arr * 32767.0).astype("<i2")
    return pcm16.tobytes()


def capturar_tom_teste(manager: ClienteManager, stop_event: threading.Event) -> None:
    """Gera um tom contínuo de 440 Hz para testar a ligação sem áudio externo."""
    print("[i] Modo de teste activo: a emitir tom de 440 Hz...")
    fase = 0.0
    incremento = 2.0 * math.pi * 440.0 / SAMPLE_RATE
    amplitude = 8000

    while not stop_event.is_set():
        inicio = time.monotonic()
        amostras = bytearray(BLOCK_FRAMES * 4)
        offset = 0
        for _ in range(BLOCK_FRAMES):
            valor = int(math.sin(fase) * amplitude)
            struct.pack_into("<hh", amostras, offset, valor, valor)
            offset += 4
            fase += incremento
            if fase >= 2.0 * math.pi:
                fase -= 2.0 * math.pi

        manager.enviar_para_todos(bytes(amostras))
        decorrido = time.monotonic() - inicio
        espera = (BLOCK_FRAMES / SAMPLE_RATE) - decorrido
        if espera > 0:
            time.sleep(espera)


def tentar_captura_pyaudiowpatch(manager: ClienteManager, stop_event: threading.Event) -> bool:
    """Captura áudio do sistema no Windows usando PyAudioWPatch (WASAPI loopback)."""
    try:
        import pyaudiowpatch as pyaudio
        import numpy as np
    except ImportError:
        return False

    p = pyaudio.PyAudio()
    try:
        wasapi_info = p.get_host_api_info_by_type(pyaudio.paWASAPI)
        default_speakers = p.get_device_info_by_index(wasapi_info["defaultOutputDevice"])

        if not default_speakers.get("isLoopbackDevice", False):
            for loopback in p.get_loopback_device_info_generator():
                if default_speakers["name"] in loopback["name"]:
                    default_speakers = loopback
                    break

        taxa_nativa = int(default_speakers["defaultSampleRate"])
        canais_nativos = min(int(default_speakers["maxInputChannels"]), 2)
        if canais_nativos < 1:
            canais_nativos = 2

        print(f"[✓] Captura WASAPI Loopback: {default_speakers['name']} ({taxa_nativa} Hz)")

        frames_bloco = max(256, int(taxa_nativa * 0.02))
        stream = p.open(
            format=pyaudio.paInt16,
            channels=canais_nativos,
            rate=taxa_nativa,
            frames_per_buffer=frames_bloco,
            input=True,
            input_device_index=default_speakers["index"],
        )

        try:
            while not stop_event.is_set():
                raw = stream.read(frames_bloco, exception_on_overflow=False)
                if taxa_nativa == SAMPLE_RATE and canais_nativos == CHANNELS:
                    manager.enviar_para_todos(raw)
                else:
                    arr = np.frombuffer(raw, dtype="<i2").reshape(-1, canais_nativos).astype(np.float32) / 32768.0
                    if taxa_nativa != SAMPLE_RATE:
                        novos_frames = max(1, int(len(arr) * SAMPLE_RATE / taxa_nativa))
                        idx_origem = np.linspace(0, len(arr) - 1, len(arr))
                        idx_destino = np.linspace(0, len(arr) - 1, novos_frames)
                        arr = np.column_stack([
                            np.interp(idx_destino, idx_origem, arr[:, c]) for c in range(canais_nativos)
                        ])
                    manager.enviar_para_todos(float32_para_pcm16(arr))
        finally:
            stream.stop_stream()
            stream.close()
    finally:
        p.terminate()

    return True


def tentar_captura_soundcard(manager: ClienteManager, stop_event: threading.Event) -> bool:
    """Captura áudio loopback multiplataforma usando a biblioteca soundcard."""
    try:
        import soundcard as sc
    except ImportError:
        return False

    speaker = sc.default_speaker()
    mic = sc.get_microphone(id=str(speaker.id), include_loopback=True)
    print(f"[✓] Captura Loopback (soundcard): {speaker.name}")

    with mic.recorder(samplerate=SAMPLE_RATE, channels=CHANNELS, blocksize=BLOCK_FRAMES) as recorder:
        while not stop_event.is_set():
            data = recorder.record(numframes=BLOCK_FRAMES)
            manager.enviar_para_todos(float32_para_pcm16(data))

    return True


def tentar_captura_sounddevice(
    manager: ClienteManager,
    stop_event: threading.Event,
    device_index: Optional[int] = None,
) -> bool:
    """Captura áudio usando sounddevice (útil em Linux PulseAudio/PipeWire ou macOS BlackHole)."""
    try:
        import sounddevice as sd
    except ImportError:
        return False

    if device_index is None:
        info = sd.query_devices(kind="input")
        nome = info["name"]
    else:
        info = sd.query_devices(device_index)
        nome = info["name"]

    print(f"[✓] Captura (sounddevice): {nome}")

    def callback(indata, frames, time_info, status):
        if not stop_event.is_set():
            manager.enviar_para_todos(float32_para_pcm16(indata))

    with sd.InputStream(
        samplerate=SAMPLE_RATE,
        channels=CHANNELS,
        dtype="float32",
        blocksize=BLOCK_FRAMES,
        device=device_index,
        callback=callback,
    ):
        while not stop_event.is_set():
            stop_event.wait(0.2)

    return True


def iniciar_recepcao_microfone(port: int, nome_pc: str, stop_event: threading.Event) -> None:
    """Recebe áudio do microfone do telemóvel via UDP porta 5000 e reproduz no PC."""
    threading.Thread(
        target=iniciar_beacon_descoberta,
        args=(nome_pc, port, stop_event, "AUDIOBRIDGE_PC_MIC"),
        daemon=True,
    ).start()

    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    sock.bind(("0.0.0.0", port))
    sock.settimeout(1.0)

    try:
        import sounddevice as sd
        import numpy as np
        stream = sd.OutputStream(samplerate=SAMPLE_RATE, channels=CHANNELS, dtype="int16", blocksize=BLOCK_FRAMES)
        stream.start()
        print(f"[✓] Microfone sem fios activo (sounddevice) na porta UDP {port}")
        try:
            while not stop_event.is_set():
                try:
                    data, _ = sock.recvfrom(8192)
                    if len(data) > 8:
                        pcm = data[8:]
                        aligned = len(pcm) - (len(pcm) % 4)
                        if aligned > 0:
                            arr = np.frombuffer(pcm[:aligned], dtype="<i2").reshape(-1, CHANNELS)
                            stream.write(arr)
                except socket.timeout:
                    continue
        finally:
            stream.stop()
            stream.close()
    except ImportError:
        try:
            import pyaudiowpatch as pyaudio
        except ImportError:
            try:
                import pyaudio
            except ImportError:
                print("[!] Instale 'sounddevice numpy' ou 'pyaudiowpatch' para reproduzir o microfone no PC.")
                sock.close()
                return

        p = pyaudio.PyAudio()
        stream = p.open(format=pyaudio.paInt16, channels=CHANNELS, rate=SAMPLE_RATE, output=True, frames_per_buffer=BLOCK_FRAMES)
        print(f"[✓] Microfone sem fios activo (PyAudio) na porta UDP {port}")
        try:
            while not stop_event.is_set():
                try:
                    data, _ = sock.recvfrom(8192)
                    if len(data) > 8:
                        pcm = data[8:]
                        aligned = len(pcm) - (len(pcm) % 4)
                        if aligned > 0:
                            stream.write(pcm[:aligned])
                except socket.timeout:
                    continue
        finally:
            stream.stop_stream()
            stream.close()
            p.terminate()
    finally:
        sock.close()


def main() -> None:
    parser = argparse.ArgumentParser(description="AudioBridge PC — Transmitir ou receber áudio entre PC e Android")
    parser.add_argument("--port", type=int, default=DEFAULT_PORT, help="Porta TCP/UDP (padrão: 5000)")
    parser.add_argument("--name", type=str, default=platform.node() or "Computador", help="Nome visível na aba Canais")
    parser.add_argument("--connect", type=str, default=None, help="IP(s) do(s) telemóvel(is) separados por vírgula")
    parser.add_argument("--mic", action="store_true", help="Receber áudio do microfone do telemóvel no PC")
    parser.add_argument("--device", type=int, default=None, help="Índice do dispositivo de entrada para sounddevice")
    parser.add_argument("--test-tone", action="store_true", help="Emitir tom de teste de 440 Hz em vez do áudio do sistema")
    args = parser.parse_args()

    manager = ClienteManager()
    stop_event = threading.Event()
    ips = obter_ips_locais()

    if args.mic:
        print("=" * 62)
        print(f"  AudioBridge PC (Microfone sem fios) — '{args.name}'")
        print(f"  IP(s) do PC: {', '.join(ips)} | Porta UDP: {args.port}")
        print(f"  No telemóvel: seleccione '{args.name}' em Canais e prima Emitir")
        print("=" * 62)
        try:
            iniciar_recepcao_microfone(args.port, args.name, stop_event)
        except KeyboardInterrupt:
            print("\n[i] A encerrar...")
        finally:
            stop_event.set()
        return

    if args.connect:
        targets = [ip.strip() for ip in args.connect.split(",") if ip.strip()]
        for target in targets:
            threading.Thread(
                target=iniciar_push_tcp,
                args=(target, args.port, manager, stop_event),
                daemon=True,
            ).start()
    else:
        threading.Thread(
            target=iniciar_servidor_tcp,
            args=(args.port, manager, stop_event),
            daemon=True,
        ).start()

        threading.Thread(
            target=iniciar_beacon_descoberta,
            args=(args.name, args.port, stop_event),
            daemon=True,
        ).start()

    print("=" * 62)
    print(f"  AudioBridge PC activo — '{args.name}'")
    if args.connect:
        print(f"  Modo Directo -> a enviar para {args.connect} (porta {args.port})")
        print("  No(s) telemóvel(is): Receptor > Telemóvel > premir Ouvir")
    else:
        print(f"  Wi-Fi  : Receptor > Computador | IP(s): {', '.join(ips)}")
        print(f"  Cabo USB: adb forward tcp:{args.port} tcp:{args.port} (IP 127.0.0.1)")
        if platform.system() == "Windows":
            print("  Nota Firewall: se o telemóvel não ligar, permita Python na")
            print("                 Firewall do Windows OU use --connect <IP_TELEMOVEL>")
    print("=" * 62)

    try:
        if args.test_tone:
            capturar_tom_teste(manager, stop_event)
            return

        if platform.system() == "Windows" and tentar_captura_pyaudiowpatch(manager, stop_event):
            return

        if tentar_captura_soundcard(manager, stop_event):
            return

        if tentar_captura_sounddevice(manager, stop_event, args.device):
            return

        print("\n[!] Nenhuma biblioteca de captura de áudio encontrada.")
        print("    Instale uma das opções abaixo e execute novamente:")
        if platform.system() == "Windows":
            print("      pip install pyaudiowpatch numpy")
        else:
            print("      pip install soundcard numpy   (ou: pip install sounddevice numpy)")
        print("    Ou teste a ligação já com: python audiobridge_pc.py --test-tone\n")
    except KeyboardInterrupt:
        print("\n[i] A encerrar AudioBridge PC...")
    finally:
        stop_event.set()


if __name__ == "__main__":
    main()
