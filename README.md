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
- **Múltiplos Receptores em Simultâneo (Multi-Destino & Broadcast)**:
  - **PC → Vários Telemóveis**: O servidor do computador transmite para múltiplos telemóveis ligados ao mesmo tempo (via descoberta automática ou lista de IPs separados por vírgula).
  - **Telemóvel → Vários Telemóveis**: No modo *Emissor*, pode tocar no ícone de antena (**Broadcast** da sub-rede), introduzir IPs separados por vírgula (`192.168.1.20, 192.168.1.21`), ou usar o botão **`+`** na aba **Canais** para adicionar vários receptores.
- **Telemóvel como Microfone Sem Fios para o PC**:
  - No Linux (`--mic`), cria automaticamente uma fonte de microfone virtual nativa (`AudioBridge_Microfone`) via PulseAudio/PipeWire.
  - No Windows (através do menu do Tray Icon), encaminha o microfone do telemóvel para a saída seleccionada ou cabo virtual (ex.: VB-Cable).
- **Descoberta Automática de Canais (mDNS / NSD e Beacon UDP)**:
  - **Modo Público**: O receptor anuncia a sua presença na rede Wi-Fi local via `NsdManager` com um nome de canal personalizável (ex: *"Coluna da Sala"*).
  - **Modo Privado**: O receptor fica oculto na rede e aceita apenas ligações através de IP direto.
  - **Aba de Canais**: Lista telemóveis receptores e computadores (modo *Som do PC* ou *Microfone no PC*) na mesma rede para ligação com 1 toque.
- **Desempenho & Baixa Latência**:
  - Algoritmo de **Jitter Buffer** para reordenação de pacotes UDP e streaming TCP alinhado por frame estéreo para ligações ao computador.
  - Reprodução nativa via `AudioTrack` em modo `PERFORMANCE_MODE_LOW_LATENCY`.
  - Serviços de Foreground persistentes com `WakeLock` e `WifiLock` (e `MulticastLock` para Broadcast) para continuar a funcionar com o ecrã desligado.
- **Interface Responsiva, Rápida e Minimalista**:
  - Construída com **Material 3** e adaptável a telemóveis, dobráveis e tablets (layout automático de 2 colunas em ecrãs largos via `BoxWithConstraints`).
  - **Controlos na Notificação e Ecrã de Bloqueio**: Acções directas de **Silenciar / Retomar** e **Parar** sem abrir a aplicação.
  - **Atalho no Painel Rápido (Quick Settings Tile)**: Active ou pare o AudioBridge directamente a partir da barra de estado do Android.
  - **Ligação por QR Code & Recentes**: Gere um QR Code discreto no Receptor, leia-o com a câmara no Emissor e volte a ligar-se aos últimos IPs/PCs com 1 toque.

---

## 🛠️ Arquitectura Técnica

- **Linguagem**: Kotlin (Android) + PowerShell/WinForms (Windows) + Shell/PulseAudio (Linux) + Python (Alternativa multiplataforma)
- **Interface**: Jetpack Compose (Material 3)
- **SDK Mínimo**: API 29 (Android 10)
- **SDK Alvo**: API 34+
- **Formato de Áudio**: PCM 16-bit, 44100 Hz, Estéreo
- **Protocolo de Rede**:
  - **Telemóvel → Telemóvel / Microfone → PC**: UDP DatagramSocket (porta `5000`) com cabeçalho de 8 bytes + payload de 3528 bytes (~20 ms).
  - **Computador → Telemóveis**: TCP Stream PCM bruto multi-cliente (porta `5000`, `TCP_NODELAY`) + Beacon UDP de descoberta (porta `5001`).

---

## 📱 Requisitos

1. Dispositivo(s) com **Android 10 (API 29)** ou superior.
2. Dispositivos ligados à **mesma rede Wi-Fi**, **Hotspot Wi-Fi**, ou **cabo USB** (para ligação ao computador via `adb`).
3. Permissão de gravação de áudio (`RECORD_AUDIO`) e captura de ecrã (`MediaProjection`) no Emissor.
4. **No PC**:
   - **Windows**: Zero instalações (PowerShell + WinForms + WASAPI nativos do Windows 10/11).
   - **Linux**: Zero pacotes Python externos (`parec`, `pacat`, `pactl` e Python 3 da distribuição).
   - *(Opcional)* Python 3.9+ com `pyaudiowpatch` / `soundcard` e `numpy` para `pc/audiobridge_pc.py`.

---

## 🚀 Como Compilar e Instalar

### No Android
1. Clone o repositório:
   ```bash
   git clone https://github.com/Djosekispy/audiobridge-wifi.git
   cd audiobridge-wifi
   ```
2. Abra o projecto no **Android Studio (Ladybug ou mais recente)**.
3. Ligue o(s) dispositivo(s) Android via USB ou Wi-Fi ADB.
4. Execute o build no Gradle ou corra os testes unitários:
   ```bash
   ./gradlew assembleDebug
   ./gradlew :app:testDebugUnitTest
   ```
5. Instale a aplicação no(s) dispositivo(s) — ou descarregue o APK pronto diretamente na secção **Releases** do GitHub (gerado automaticamente por tag `v*` via `.github/workflows/release.yml`).
   - *(Para assinar Releases com chave própria em produção, configure os secrets `RELEASE_KEYSTORE_BASE64`, `STORE_PASSWORD` e `KEY_PASSWORD` no repositório.)*

### No Linux (PC)
Na raiz do repositório clonado, dê permissão de execução e execute o instalador para criar o comando `audiobridge` e o ícone clicável no menu de aplicações / Área de Trabalho:
```bash
chmod +x pc/audiobridge_linux.sh pc/instalar_linux.sh
./pc/instalar_linux.sh
```
*(Para actualizar após novas alterações no código, basta voltar a correr `./pc/instalar_linux.sh`. Para remover, execute `./pc/audiobridge_linux.sh --uninstall`.)*

---

## 📖 Instruções de Utilização

### Ouvir Áudio do Computador no Telemóvel (PC → 1 ou vários Telemóveis)
1. **No Windows (Tray Icon — zero instalações)**:
   - Faça duplo clique em **`pc/Iniciar_AudioBridge_PC.bat`**.
   - Aparece um ícone discreto na **área de notificação do Windows** (barra de tarefas) com controlo de *Iniciar/Parar*, cópia rápida do IP, troca de modo e envio directo para múltiplos IPs (`192.168.1.20, 192.168.1.21`).
   - Em um ou mais telemóveis, abra **Canais** e toque no seu PC (ou use **Receptor → Computador** com o IP do PC).
   - *(Para abrir em consola em vez de ícone na barra de tarefas, execute `powershell -ExecutionPolicy Bypass -File pc/AudioBridgeWin.ps1 -NoTray`.)*
2. **Em Linux (Script nativo sem dependências + Ícone clicável)**:
   - Para instalar com **ícone clicável** no menu de aplicações e na Área de Trabalho (inclui janela gráfica com botão **↻ Reload IP**):
     ```bash
     chmod +x pc/audiobridge_linux.sh pc/instalar_linux.sh
     ./pc/instalar_linux.sh
     ```
   - Ou executar directamente pelo terminal:
     ```bash
     ./pc/audiobridge_linux.sh        # Modo terminal (digite 'r' + Enter para Reload de IP)
     ./pc/audiobridge_linux.sh --gui  # Abre janela gráfica com Reload de IP e selecção de saída
     ```
   - Para enviar directamente para vários telemóveis: `./pc/audiobridge_linux.sh --connect 192.168.1.20,192.168.1.21`.
   - Para indicar uma saída manualmente: `./pc/audiobridge_linux.sh --device NOME_DA_SAIDA`.
3. **Via Cabo USB (latência mínima)**:
   - Execute no PC: `adb forward tcp:5000 tcp:5000`
   - Na app, vá a **Receptor** → **Computador**, introduza `127.0.0.1` e prima **Ouvir**.

### Usar o Telemóvel como Microfone Sem Fios no PC (Telemóvel → PC)
1. **No Windows**: Clique no ícone do AudioBridge na barra de tarefas → **Modo** → **Telemóvel -> PC (Microfone)** (pode escolher a saída de áudio ou um cabo virtual como *VB-Cable* no submenu *Saída de áudio*).
2. **No Linux**: Execute `./pc/audiobridge_linux.sh --mic` (cria automaticamente o microfone virtual **`AudioBridge_Microfone`** para Zoom, Discord, OBS, etc.).
3. **No Android**: Abra a aba **Canais** e toque no canal **Microfone no PC** do seu computador (ou vá a **Emissor → Microfone**, insira o IP do PC) e prima **Emitir**.

### Transmitir Telemóvel → Vários Telemóveis em Simultâneo
1. **Via Broadcast na sub-rede**: No **Emissor**, toque no ícone de antena ao lado do campo **IP do receptor** para preencher automaticamente o endereço de Broadcast da rede Wi-Fi (ex: `192.168.1.255`) e prima **Emitir**. Todos os receptores na aba **Receptor → Telemóvel** com *Ouvir* activo receberão o áudio em simultâneo.
2. **Via lista de IPs ou aba Canais**: Introduza vários IPs separados por vírgula (`192.168.1.20, 192.168.1.21`) ou toque em **`+`** nos canais da aba **Canais** para adicionar mais receptores.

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
