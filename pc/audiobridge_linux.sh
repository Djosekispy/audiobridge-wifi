#!/usr/bin/env bash
# ==============================================================================
# AudioBridge Linux Native — Zero dependências externas (PulseAudio / PipeWire)
# Utiliza apenas parec, pacat e pactl nativos do sistema (+ Python3 stdlib se disponível).
#
# Modos:
#   ./audiobridge_linux.sh              -> PC -> Telemóvel(is) (Servidor + aba Canais)
#   ./audiobridge_linux.sh --connect IP -> Envia directamente para 1 ou mais IPs (ex: IP1,IP2)
#   ./audiobridge_linux.sh --mic        -> Cria microfone virtual "AudioBridge Microfone" no Linux
# ==============================================================================

set -euo pipefail

PORT="${PORT:-5000}"
BEACON_PORT=5001
PC_NAME="$(hostname)"
MODE="serve"
CONNECT_IPS=""

while [[ $# -gt 0 ]]; do
    case "$1" in
        --mic)
            MODE="mic"
            shift
            ;;
        --connect)
            MODE="push"
            CONNECT_IPS="${2:-}"
            shift 2
            ;;
        --port)
            PORT="${2:-5000}"
            shift 2
            ;;
        --name)
            PC_NAME="${2:-$PC_NAME}"
            shift 2
            ;;
        -h|--help)
            echo "Uso: $0 [--serve | --connect IP1,IP2 | --mic] [--port 5000] [--name NOME]"
            exit 0
            ;;
        *)
            echo "[!] Opção desconhecida: $1"
            exit 1
            ;;
    esac
done

for cmd in pactl parec pacat; do
    if ! command -v "$cmd" >/dev/null 2>&1; then
        echo "[!] Comando '$cmd' não encontrado. Instale pulseaudio-utils ou pipewire-pulse."
        exit 1
    fi
done

if ! command -v python3 >/dev/null 2>&1; then
    echo "[!] python3 (biblioteca padrão do sistema) é necessário para gestão de sockets TCP/UDP."
    exit 1
fi

SINK_MOD_ID=""
SRC_MOD_ID=""

cleanup() {
    if [[ -n "$SRC_MOD_ID" ]]; then
        pactl unload-module "$SRC_MOD_ID" >/dev/null 2>&1 || true
    fi
    if [[ -n "$SINK_MOD_ID" ]]; then
        pactl unload-module "$SINK_MOD_ID" >/dev/null 2>&1 || true
    fi
}
trap cleanup EXIT INT TERM

get_local_ips() {
    hostname -I 2>/dev/null | tr ' ' '\n' | grep -E '^[0-9]+\.[0-9]+\.[0-9]+\.[0-9]+$' | grep -v '^127\.' | paste -sd ', ' - || echo "127.0.0.1"
}

if [[ "$MODE" == "mic" ]]; then
    echo "=============================================================="
    echo "  AudioBridge Linux — Microfone sem fios (Telemóvel -> PC)"
    echo "  IP(s) do PC : $(get_local_ips)"
    echo "  Porta UDP   : $PORT"
    echo "=============================================================="

    # Cria um sink nulo e remapeia o monitor como microfone virtual real no PulseAudio/PipeWire
    SINK_MOD_ID=$(pactl load-module module-null-sink \
        sink_name=AudioBridge_VirtualMic_Sink \
        sink_properties=device.description="AudioBridge_Saida_Interna")

    SRC_MOD_ID=$(pactl load-module module-remap-source \
        master=AudioBridge_VirtualMic_Sink.monitor \
        source_name=AudioBridge_VirtualMic \
        source_properties=device.description="AudioBridge_Microfone")

    echo "[✓] Microfone virtual criado: 'AudioBridge_Microfone'"
    echo "    Seleccione-o no Zoom, Discord, OBS ou Chrome."
    echo "    No telemóvel: escolha '$PC_NAME' na aba Canais e prima Emitir."
    echo "    Prima Ctrl+C para terminar."

    # Recebe UDP na porta 5000, remove o cabeçalho de 8 bytes e envia PCM para pacat
    python3 - "$PORT" "$BEACON_PORT" "$PC_NAME" <<'PYEOF' | pacat --playback --device=AudioBridge_VirtualMic_Sink --rate=44100 --channels=2 --format=s16le --latency-msec=30
import ipaddress, os, socket, sys, threading

port = int(sys.argv[1])
beacon_port = int(sys.argv[2])
pc_name = sys.argv[3]
stop = threading.Event()

def beacon_loop():
    msg = f"AUDIOBRIDGE_PC_MIC|{pc_name}|{port}".encode("utf-8")
    while not stop.is_set():
        try:
            s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
            s.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1)
            s.sendto(msg, ("255.255.255.255", beacon_port))
            s.close()
        except OSError:
            pass
        stop.wait(2.0)

threading.Thread(target=beacon_loop, daemon=True).start()

sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
sock.bind(("0.0.0.0", port))
out = sys.stdout.buffer

try:
    while True:
        data, _ = sock.recvfrom(8192)
        if len(data) > 8:
            pcm = data[8:]
            aligned = len(pcm) - (len(pcm) % 4)
            if aligned > 0:
                out.write(pcm[:aligned])
                out.flush()
except (KeyboardInterrupt, BrokenPipeError):
    pass
finally:
    stop.set()
    sock.close()
PYEOF
    exit 0
fi

# Modo PC -> Telemóvel(is) usando monitor nativo do sistema via parec
DEFAULT_SINK=$(pactl get-default-sink 2>/dev/null || true)
if [[ -z "$DEFAULT_SINK" ]]; then
    echo "[!] Não foi possível identificar a saída de áudio padrão do PulseAudio/PipeWire."
    exit 1
fi
MONITOR_SOURCE="${DEFAULT_SINK}.monitor"

echo "=============================================================="
echo "  AudioBridge Linux — PC -> Telemóvel(is) (parec nativo)"
echo "  Fonte       : $MONITOR_SOURCE"
echo "  IP(s) do PC : $(get_local_ips)"
echo "  Porta TCP   : $PORT"
if [[ -n "$CONNECT_IPS" ]]; then
    echo "  Destinos    : $CONNECT_IPS"
else
    echo "  Descoberta  : Visível na aba Canais como '$PC_NAME'"
fi
echo "=============================================================="
echo "  Prima Ctrl+C para terminar."

parec --format=s16le --rate=44100 --channels=2 --latency-msec=20 -d "$MONITOR_SOURCE" | \
python3 - "$PORT" "$BEACON_PORT" "$PC_NAME" "$CONNECT_IPS" <<'PYEOF'
import queue, socket, sys, threading

port = int(sys.argv[1])
beacon_port = int(sys.argv[2])
pc_name = sys.argv[3]
connect_raw = sys.argv[4].strip()

stop = threading.Event()
lock = threading.Lock()
clients = []

def add_client():
    q = queue.Queue(maxsize=25)
    with lock:
        clients.append(q)
    return q

def remove_client(q):
    with lock:
        if q in clients:
            clients.remove(q)

def broadcast(chunk):
    with lock:
        snap = list(clients)
    for q in snap:
        if q.full():
            try:
                q.get_nowait()
            except queue.Empty:
                pass
        try:
            q.put_nowait(chunk)
        except queue.Full:
            pass

def serve_client(conn, addr):
    print(f"[+] Telemóvel ligado: {addr[0]}:{addr[1]}", file=sys.stderr)
    q = add_client()
    try:
        conn.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
        while not stop.is_set():
            data = q.get()
            conn.sendall(data)
    except OSError:
        pass
    finally:
        remove_client(q)
        try:
            conn.close()
        except OSError:
            pass
        print(f"[-] Telemóvel desligado: {addr[0]}:{addr[1]}", file=sys.stderr)

def tcp_server():
    srv = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    srv.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    srv.bind(("0.0.0.0", port))
    srv.listen(8)
    srv.settimeout(1.0)
    try:
        while not stop.is_set():
            try:
                conn, addr = srv.accept()
                threading.Thread(target=serve_client, args=(conn, addr), daemon=True).start()
            except socket.timeout:
                continue
    finally:
        srv.close()

def push_worker(target_ip):
    while not stop.is_set():
        q = add_client()
        sock = None
        try:
            sock = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
            sock.settimeout(4.0)
            sock.connect((target_ip, port))
            sock.settimeout(None)
            sock.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
            print(f"[✓] Ligado a {target_ip}:{port}", file=sys.stderr)
            while not stop.is_set():
                try:
                    sock.sendall(q.get(timeout=0.5))
                except queue.Empty:
                    continue
        except OSError:
            if not stop.is_set():
                stop.wait(2.0)
        finally:
            remove_client(q)
            if sock is not None:
                try:
                    sock.close()
                except OSError:
                    pass

def beacon_loop():
    msg = f"AUDIOBRIDGE_PC|{pc_name}|{port}".encode("utf-8")
    while not stop.is_set():
        try:
            s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
            s.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1)
            s.sendto(msg, ("255.255.255.255", beacon_port))
            s.close()
        except OSError:
            pass
        stop.wait(2.0)

if connect_raw:
    for ip in [x.strip() for x in connect_raw.split(",") if x.strip()]:
        threading.Thread(target=push_worker, args=(ip,), daemon=True).start()
else:
    threading.Thread(target=tcp_server, daemon=True).start()
    threading.Thread(target=beacon_loop, daemon=True).start()

stdin = sys.stdin.buffer
try:
    while not stop.is_set():
        chunk = stdin.read(3528)
        if not chunk:
            break
        broadcast(chunk)
except KeyboardInterrupt:
    pass
finally:
    stop.set()
PYEOF
