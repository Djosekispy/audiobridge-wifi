# Sugestões e Roadmap de Contribuições — AudioBridge 🎧⚡

Este documento reúne ideias e melhorias planeadas para o **AudioBridge**. Se quiser contribuir para o projecto, escolha um dos itens abaixo, abra uma *Issue* a indicar que vai trabalhar nele (para evitar trabalho duplicado) e envie o seu *Pull Request*.

> **Princípio do projecto:** manter a interface simples, leve e intuitiva, evitando sobrecarga visual para o utilizador final.

---

## 1. Áudio, Latência e Qualidade

- [ ] **Compressão leve de áudio (Opus)**
  - Substituir ou tornar opcional o envio de PCM bruto (~1,4 Mbps) pelo codec **Opus**, reduzindo o tráfego de rede em mais de 80% e melhorando a estabilidade em redes Wi-Fi congestionadas.
- [ ] **Modo Boost de Volume / Amplificador**
  - Adicionar um controlo de ganho suave no Receptor (ex.: `100%` até `150%–200%` com limitador para evitar distorção), útil para filmes ou vídeos com áudio baixo no PC.
- [ ] **Perfis de latência adaptativos (Modo Cinema vs. Baixa Latência)**
  - Permitir alternar entre *Latência Mínima* (ideal para jogos ou voz/microfone) e *Estabilidade Máxima* (buffer ligeiramente maior para filmes sem interrupções).
- [ ] **Reconexão automática**
  - Tentar restabelecer automaticamente a ligação TCP/UDP caso o Wi-Fi oscile temporariamente, sem obrigar o utilizador a premir novamente *Ouvir*.

---

## 2. Computador (PC) e Multiplataforma

- [ ] **Múltiplos receptores em simultâneo (Broadcast / Multicast)**
  - Permitir que o PC ou um telemóvel emissor envie o mesmo áudio para **2 ou mais telemóveis ao mesmo tempo**.
- [ ] **Ícone discreto na barra de tarefas no Windows (Tray Icon)**
  - Criar uma interface minimalista na área de notificação do Windows (usando PowerShell/WinForms nativo, mantendo zero instalações) com controlo de *Ligar/Desligar* e exibição rápida do IP.
- [ ] **Telemóvel como Microfone para o PC**
  - Permitir usar o modo *Emissor (Microfone)* do Android como microfone sem fios reconhecido pelo computador.
- [ ] **Script nativo sem dependências para Linux**
  - Adicionar um atalho `.sh` na pasta `pc/` utilizando `parec` / `pactl` (PulseAudio/PipeWire) nativos do Linux, sem necessidade de instalar bibliotecas Python.

---

## 3. Experiência de Utilização (UX) no Android

- [ ] **Controlos rápidos na notificação e ecrã de bloqueio**
  - Adicionar acções de **Silenciar / Retomar** e **Parar** directamente na notificação persistente do serviço em segundo plano.
- [ ] **Quick Settings Tile (Atalho no painel rápido do Android)**
  - Permitir activar ou parar o AudioBridge directamente a partir dos atalhos rápidos da barra de estado do Android.
- [ ] **Histórico de ligações recentes**
  - Guardar os últimos IPs/computadores utilizados para permitir ligação rápida com 1 toque.
- [ ] **Ligação por QR Code**
  - Gerar um QR Code discreto no modo *Receptor* para que o telemóvel emissor leia o IP instantaneamente através da câmara.

---

## 4. Rede, Segurança e Comunidade Open Source

- [ ] **PIN opcional ou confirmação de ligação**
  - Em redes Wi-Fi públicas ou partilhadas, pedir confirmação ou PIN antes de aceitar uma transmissão recebida de outro dispositivo.
- [ ] **Workflow de CI no GitHub Actions**
  - Configurar compilação automática do projecto (`assembleDebug`) e execução dos testes unitários a cada *Pull Request*.
- [ ] **Testes unitários adicionais**
  - Expandir a cobertura de testes para o `JitterBuffer`, conversão/alinhamento de áudio PCM e gestão de ligações de rede.
- [ ] **Publicação de APK nas Releases do GitHub**
  - Automatizar a geração do APK de lançamento na secção *Releases* para utilizadores que queiram testar directamente sem compilar no Android Studio.

---

## Como Contribuir

1. Faça um **Fork** do repositório (`https://github.com/Djosekispy/audiobridge-wifi`).
2. Crie uma branch descritiva (`git checkout -b feat/nome-da-melhoria`).
3. Mantenha o código limpo, modular e alinhado com a interface minimalista da app.
4. Abra um **Pull Request** a descrever a alteração realizada e como testá-la.
