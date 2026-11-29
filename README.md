# AudioBridge 📻⚡

**AudioBridge** é uma aplicação Android nativa desenvolvida em **Kotlin** e **Jetpack Compose** que permite transmitir o áudio de um telemóvel para outro através da rede Wi-Fi local ou Hotspot, em tempo real e com baixíssima latência (< 100 ms).

Com a **AudioBridge**, qualquer telemóvel Android sobresselente pode ser transformado numa **coluna de som sem fios**, num **amplificador de áudio** ou num **sistema Walkie-Talkie / Megafone**.

---

## 🌟 Principais Funcionalidades

- **Dois Modos numa Única App**:
  - **Modo Emissor (Sender)**: Captura o áudio interno do sistema (músicas, jogos, vídeos) ou o microfone do dispositivo e envia pela rede.
  - **Modo Receptor (Receiver)**: Recebe áudio de outro telemóvel (UDP/TCP) ou directamente de um **computador (Windows, Linux, macOS)** via Wi-Fi ou cabo USB.
- **Selecção de Fonte de Áudio**:
  - **No Emissor**: **Áudio do Sistema** (`AudioPlaybackCaptureConfiguration`) ou **Microfone** em tempo real (`AudioRecord`).
  - **No Receptor**: **Telemóvel** (escuta na rede local) ou **Computador** (liga-se ao IP do PC por TCP de baixa latência).
- **Descoberta Automática de Canais (mDNS / NSD e Beacon UDP)**:
  - **Modo Público**: O receptor anuncia a sua presença na rede Wi-Fi local via `NsdManager` com um nome de canal personalizável (ex: *"Coluna da Sala"*).
  - **Modo Privado**: O receptor fica oculto na rede e aceita apenas ligações através de IP direto.
  - **Aba de Canais**: Lista tanto telemóveis receptores como computadores a emitir áudio na mesma rede para ligação com 1 toque.
- **Desempenho & Baixa Latência**:
  - Algoritmo de **Jitter Buffer** para reordenação de pacotes UDP e streaming TCP alinhado por frame estéreo para ligações ao computador.
  - Reprodução nativa via `AudioTrack` em modo `PERFORMANCE_MODE_LOW_LATENCY`.
  - Serviços de Foreground persistentes com `WakeLock` e `WifiLock` para continuar a funcionar com o ecrã desligado.
- **Interface Responsiva e Minimalista**:
  - Construída com **Material 3** e adaptável a telemóveis, dobráveis e tablets (layout automático de 2 colunas em ecrãs largos via `BoxWithConstraints`).

---

## 🛠️ Arquitectura Técnica

- **Linguagem**: Kotlin (Android) + Python (Companion PC)
- **Interface**: Jetpack Compose (Material 3)
- **SDK Mínimo**: API 29 (Android 10)
- **SDK Alvo**: API 34+
- **Formato de Áudio**: PCM 16-bit, 44100 Hz, Estéreo
- **Protocolo de Rede**:
  - **Telemóvel → Telemóvel**: UDP DatagramSocket (porta `5000`) com cabeçalho de 8 bytes + payload de 3528 bytes (~20 ms).
  - **Computador → Telemóvel**: TCP Stream PCM bruto (porta `5000`, `TCP_NODELAY`) + Beacon UDP de descoberta (porta `5001`).

---

## 📱 Requisitos

1. Dispositivo(s) com **Android 10 (API 29)** ou superior.
2. Dispositivos ligados à **mesma rede Wi-Fi**, **Hotspot Wi-Fi**, ou **cabo USB** (para ligação ao computador via `adb`).
3. Permissão de gravação de áudio (`RECORD_AUDIO`) e captura de ecrã (`MediaProjection`) no Emissor.
4. *(Opcional — para PC)* Python 3.9+ com `pyaudiowpatch` (Windows) ou `soundcard` / `sounddevice` (Linux/macOS) e `numpy`.

---

## 🚀 Como Compilar e Executar

1. Clone o repositório:
   ```bash
   git clone https://github.com/Djosekispy/AudioBridge-Transmiss-o-de-udio-entre-telem-veis-Android-via-Wi-Fi.git
   ```
2. Abra o projecto no **Android Studio (Ladybug ou mais recente)**.
3. Ligue o(s) dispositivo(s) Android via USB ou Wi-Fi ADB.
4. Execute o build no Gradle:
   ```bash
   ./gradlew assembleDebug
   ```
5. Instale a aplicação no(s) dispositivo(s).

---

## 📖 Instruções de Utilização

### Ouvir Áudio do Computador no Telemóvel (PC → Telemóvel)
1. **No Windows (Zero Instalações — recomendado)**:
   - Faça duplo clique em **`pc/Iniciar_AudioBridge_PC.bat`** (usa apenas PowerShell e WASAPI nativos do Windows 10/11, sem instalar Python nem drivers).
   - Prima **ENTER** para modo automático (o PC aparece na aba **Canais** e aceita ligações em **Receptor → Computador**), **ou** escreva o IP mostrado no ecrã do telemóvel em **Receptor → Telemóvel** para ligar directamente sem precisar de permissões na Firewall.
2. **Em Linux / macOS (ou alternativa em Python)**:
   - Instale as dependências (`pip install soundcard numpy`) e execute `python pc/audiobridge_pc.py` (ou `--connect <IP_DO_TELEMOVEL>`).
3. **Via Cabo USB (latência mínima)**:
   - Execute no PC: `adb forward tcp:5000 tcp:5000`
   - Na app, vá a **Receptor** → **Computador**, introduza `127.0.0.1` e prima **Ouvir**.

### Conectar Telemóvel para Telemóvel por Descoberta Automática
1. **No Telemóvel B (Receptor)**:
   - Abra a app na aba **Receptor** → **Telemóvel**.
   - Mantenha a opção **Canal público** activa e introduza o nome do canal (ex: *"Coluna Quarto"*).
   - Prima **Ouvir**.
2. **No Telemóvel A (Emissor)**:
   - Abra a app na aba **Canais** e seleccione o canal do Telemóvel B.
   - Prima **Emitir** na aba Emissor para iniciar a transmissão em tempo real.

### Conectar por IP Directo (Modo Privado)
1. No **Receptor**, anote o endereço IP mostrado no ecrã (ex: `192.168.1.45`).
2. No **Emissor**, cole ou introduza o IP no campo **IP do receptor** e prima **Emitir**.

---

## ⚡ Dicas para Minimizar a Latência

- **Utilize Wi-Fi de 5 GHz ou Hotspot Directo**: A banda de 5 GHz reduz drasticamente o *jitter*. Criar um Hotspot directo no telemóvel emissor reduz a latência para menos de 40 ms.
- **Desative o Bluetooth**: Em alguns dispositivos, a antena partilhada Wi-Fi/Bluetooth pode causar pequenos atrasos no tráfego UDP.

---

## 🔒 Protecção de Conteúdos (DRM)

Algumas aplicações (como Netflix, aplicações bancárias ou chamadas telefónicas) bloqueiam nativamente a captura de áudio pelo sistema operativo Android por razões de segurança. Nesses casos, a transmissão emitirá silêncio por limitação do próprio sistema Android.

---

## 📄 Licença

Este projecto está licenciado sob a licença MIT - veja o ficheiro [LICENSE](LICENSE) para mais detalhes.
