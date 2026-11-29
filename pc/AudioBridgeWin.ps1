<#
.SYNOPSIS
    AudioBridge Windows Native — Transmissao de audio do PC para Android sem instalacoes.
.DESCRIPTION
    Usa exclusivamente PowerShell e .NET/WASAPI nativos do Windows 10/11 para capturar
    o som do computador (Loopback) e enviar em tempo real (PCM 16-bit, 44100 Hz, Estereo)
    para a app AudioBridge no telemovel.
.EXAMPLE
    .\AudioBridgeWin.ps1
    .\AudioBridgeWin.ps1 -Connect 192.168.1.45
#>
param(
    [string]$Connect = "",
    [int]$Port = 5000,
    [string]$Name = $env:COMPUTERNAME
)

$ErrorActionPreference = "Stop"

$csharpCode = @'
using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Net;
using System.Net.NetworkInformation;
using System.Net.Sockets;
using System.Runtime.InteropServices;
using System.Text;
using System.Threading;

namespace AudioBridgeWin
{
    [ComImport, Guid("BCDE0395-E52F-467C-8E3D-C4579291692E")]
    internal class MMDeviceEnumeratorComObject
    {
    }

    [ComImport, Guid("A95664D2-9614-4F35-A746-DE8DB63617E6"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    internal interface IMMDeviceEnumerator
    {
        [PreserveSig]
        int EnumAudioEndpoints(int dataFlow, int dwStateMask, out IntPtr ppDevices);

        [PreserveSig]
        int GetDefaultAudioEndpoint(int dataFlow, int role, out IMMDevice ppEndpoint);
    }

    [ComImport, Guid("D666063F-1587-4E43-81F1-B948E807363F"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    internal interface IMMDevice
    {
        [PreserveSig]
        int Activate(ref Guid iid, int dwClsCtx, IntPtr pActivationParams, [MarshalAs(UnmanagedType.IUnknown)] out object ppInterface);
    }

    [ComImport, Guid("1CB9AD4C-DBFA-4c32-B178-C2F568A703B2"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    internal interface IAudioClient
    {
        [PreserveSig]
        int Initialize(int ShareMode, int StreamFlags, long hnsBufferDuration, long hnsPeriodicity, IntPtr pFormat, IntPtr AudioSessionGuid);

        [PreserveSig]
        int GetBufferSize(out uint pNumBufferFrames);

        [PreserveSig]
        int GetStreamLatency(out long phnsLatency);

        [PreserveSig]
        int GetCurrentPadding(out uint pNumPaddingFrames);

        [PreserveSig]
        int IsFormatSupported(int ShareMode, IntPtr pFormat, out IntPtr ppClosestMatch);

        [PreserveSig]
        int GetMixFormat(out IntPtr ppDeviceFormat);

        [PreserveSig]
        int GetDevicePeriod(out long phnsDefaultDevicePeriod, out long phnsMinimumDevicePeriod);

        [PreserveSig]
        int Start();

        [PreserveSig]
        int Stop();

        [PreserveSig]
        int Reset();

        [PreserveSig]
        int SetEventHandle(IntPtr eventHandle);

        [PreserveSig]
        int GetService(ref Guid riid, [MarshalAs(UnmanagedType.IUnknown)] out object ppv);
    }

    [ComImport, Guid("C8ADBD64-E71E-48a0-A4DE-185C395CD317"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    internal interface IAudioCaptureClient
    {
        [PreserveSig]
        int GetBuffer(out IntPtr ppData, out uint pNumFramesToRead, out int pdwFlags, out ulong pu64DevicePosition, out ulong pu64QPCPosition);

        [PreserveSig]
        int ReleaseBuffer(uint NumFramesRead);

        [PreserveSig]
        int GetNextPacketSize(out uint pNumFramesInNextPacket);
    }

    public sealed class ClientManager
    {
        private readonly object _lock = new object();
        private readonly List<Queue<byte[]>> _queues = new List<Queue<byte[]>>();

        public Queue<byte[]> AddClient()
        {
            var q = new Queue<byte[]>();
            lock (_lock)
            {
                _queues.Add(q);
            }
            return q;
        }

        public void RemoveClient(Queue<byte[]> q)
        {
            lock (_lock)
            {
                _queues.Remove(q);
            }
        }

        public void Broadcast(byte[] data)
        {
            List<Queue<byte[]>> snapshot;
            lock (_lock)
            {
                if (_queues.Count == 0) return;
                snapshot = new List<Queue<byte[]>>(_queues);
            }

            for (int i = 0; i < snapshot.Count; i++)
            {
                Queue<byte[]> q = snapshot[i];
                lock (q)
                {
                    while (q.Count >= 25)
                    {
                        q.Dequeue();
                    }
                    q.Enqueue(data);
                    Monitor.PulseAll(q);
                }
            }
        }
    }

    public static class AudioBridgeServer
    {
        private const int TargetSampleRate = 44100;
        private const int TargetChannels = 2;
        private const int ChunkBytes = 3528; // 882 frames * 4 bytes (~20 ms)
        private const int BeaconPort = 5001;

        private const int AUDCLNT_SHAREMODE_SHARED = 0;
        private const int AUDCLNT_STREAMFLAGS_LOOPBACK = 0x00020000;
        private const int AUDCLNT_BUFFERFLAGS_SILENT = 0x00000002;

        private static readonly Guid IID_IAudioClient = new Guid("1CB9AD4C-DBFA-4c32-B178-C2F568A703B2");
        private static readonly Guid IID_IAudioCaptureClient = new Guid("C8ADBD64-E71E-48a0-A4DE-185C395CD317");
        private static readonly Guid KSDATAFORMAT_SUBTYPE_IEEE_FLOAT = new Guid("00000003-0000-0010-8000-00aa00389b71");
        private static readonly Guid KSDATAFORMAT_SUBTYPE_PCM = new Guid("00000001-0000-0010-8000-00aa00389b71");

        private static volatile bool _running = true;

        public static List<string> GetLocalIPv4Addresses()
        {
            var ips = new List<string>();
            try
            {
                foreach (NetworkInterface ni in NetworkInterface.GetAllNetworkInterfaces())
                {
                    if (ni.OperationalStatus != OperationalStatus.Up) continue;
                    if (ni.NetworkInterfaceType == NetworkInterfaceType.Loopback) continue;

                    IPInterfaceProperties props = ni.GetIPProperties();
                    foreach (UnicastIPAddressInformation ua in props.UnicastAddresses)
                    {
                        if (ua.Address.AddressFamily == AddressFamily.InterNetwork)
                        {
                            string ip = ua.Address.ToString();
                            if (!ip.StartsWith("127.") && !ip.StartsWith("169.254.") && !ips.Contains(ip))
                            {
                                ips.Add(ip);
                            }
                        }
                    }
                }
            }
            catch
            {
            }

            if (ips.Count == 0)
            {
                ips.Add("127.0.0.1");
            }
            return ips;
        }

        public static void Run(string connectIp, int port, string pcName)
        {
            _running = true;
            var manager = new ClientManager();

            Console.CancelKeyPress += delegate(object sender, ConsoleCancelEventArgs e)
            {
                e.Cancel = true;
                _running = false;
            };

            if (!string.IsNullOrEmpty(connectIp))
            {
                var pushThread = new Thread(delegate() { RunPushClient(connectIp.Trim(), port, manager); });
                pushThread.IsBackground = true;
                pushThread.Start();
            }
            else
            {
                var tcpThread = new Thread(delegate() { RunTcpServer(port, manager); });
                tcpThread.IsBackground = true;
                tcpThread.Start();

                var beaconThread = new Thread(delegate() { RunBeaconLoop(pcName, port); });
                beaconThread.IsBackground = true;
                beaconThread.Start();
            }

            RunWasapiLoopbackCapture(manager);
        }

        private static void RunTcpServer(int port, ClientManager manager)
        {
            TcpListener listener = null;
            try
            {
                listener = new TcpListener(IPAddress.Any, port);
                listener.Start();

                while (_running)
                {
                    if (!listener.Pending())
                    {
                        Thread.Sleep(50);
                        continue;
                    }

                    TcpClient client = listener.AcceptTcpClient();
                    var clientThread = new Thread(delegate() { HandleConnectedClient(client, manager); });
                    clientThread.IsBackground = true;
                    clientThread.Start();
                }
            }
            catch (Exception ex)
            {
                Console.WriteLine("[!] Erro no servidor TCP porta " + port + ": " + ex.Message);
            }
            finally
            {
                if (listener != null)
                {
                    try { listener.Stop(); } catch { }
                }
            }
        }

        private static void HandleConnectedClient(TcpClient client, ClientManager manager)
        {
            string remote = "Telemovel";
            try { remote = client.Client.RemoteEndPoint.ToString(); } catch { }
            Console.WriteLine("[+] Telemovel ligado: " + remote);

            Queue<byte[]> queue = manager.AddClient();
            try
            {
                client.NoDelay = true;
                NetworkStream stream = client.GetStream();
                stream.WriteTimeout = 3000;

                while (_running && client.Connected)
                {
                    byte[] packet = null;
                    lock (queue)
                    {
                        while (queue.Count == 0 && _running)
                        {
                            Monitor.Wait(queue, 200);
                        }
                        if (queue.Count > 0)
                        {
                            packet = queue.Dequeue();
                        }
                    }

                    if (packet != null)
                    {
                        stream.Write(packet, 0, packet.Length);
                    }
                }
            }
            catch
            {
            }
            finally
            {
                manager.RemoveClient(queue);
                try { client.Close(); } catch { }
                Console.WriteLine("[-] Telemovel desligado: " + remote);
            }
        }

        private static void RunPushClient(string targetIp, int port, ClientManager manager)
        {
            while (_running)
            {
                Queue<byte[]> queue = manager.AddClient();
                TcpClient client = null;
                try
                {
                    Console.WriteLine("[i] A ligar ao telemovel " + targetIp + ":" + port + "...");
                    client = new TcpClient();
                    IAsyncResult ar = client.BeginConnect(targetIp, port, null, null);
                    if (!ar.AsyncWaitHandle.WaitOne(TimeSpan.FromSeconds(4)))
                    {
                        throw new TimeoutException("Tempo limite excedido.");
                    }
                    client.EndConnect(ar);
                    client.NoDelay = true;

                    Console.WriteLine("[OK] Ligado ao telemovel " + targetIp + ":" + port + "! A transmitir audio...");
                    NetworkStream stream = client.GetStream();
                    stream.WriteTimeout = 3000;

                    while (_running && client.Connected)
                    {
                        byte[] packet = null;
                        lock (queue)
                        {
                            while (queue.Count == 0 && _running)
                            {
                                Monitor.Wait(queue, 200);
                            }
                            if (queue.Count > 0)
                            {
                                packet = queue.Dequeue();
                            }
                        }

                        if (packet != null)
                        {
                            stream.Write(packet, 0, packet.Length);
                        }
                    }
                }
                catch (Exception ex)
                {
                    if (_running)
                    {
                        Console.WriteLine("[!] Falha ao ligar a " + targetIp + ":" + port + " (" + ex.Message + "). Nova tentativa em 2s...");
                    }
                }
                finally
                {
                    manager.RemoveClient(queue);
                    if (client != null)
                    {
                        try { client.Close(); } catch { }
                    }
                }

                for (int i = 0; i < 20 && _running; i++)
                {
                    Thread.Sleep(100);
                }
            }
        }

        private static void RunBeaconLoop(string pcName, int port)
        {
            byte[] payload = Encoding.UTF8.GetBytes("AUDIOBRIDGE_PC|" + pcName + "|" + port);
            while (_running)
            {
                List<string> ips = GetLocalIPv4Addresses();
                for (int i = 0; i < ips.Count; i++)
                {
                    UdpClient udp = null;
                    try
                    {
                        IPAddress localIp = IPAddress.Parse(ips[i]);
                        udp = new UdpClient(new IPEndPoint(localIp, 0));
                        udp.EnableBroadcast = true;
                        udp.Send(payload, payload.Length, new IPEndPoint(IPAddress.Broadcast, BeaconPort));

                        byte[] b = localIp.GetAddressBytes();
                        b[3] = 255;
                        udp.Send(payload, payload.Length, new IPEndPoint(new IPAddress(b), BeaconPort));
                    }
                    catch
                    {
                    }
                    finally
                    {
                        if (udp != null)
                        {
                            try { udp.Close(); } catch { }
                        }
                    }
                }

                for (int i = 0; i < 20 && _running; i++)
                {
                    Thread.Sleep(100);
                }
            }
        }

        private static void RunWasapiLoopbackCapture(ClientManager manager)
        {
            var captureThread = new Thread(delegate()
            {
                CaptureLoopInternal(manager);
            });
            captureThread.SetApartmentState(ApartmentState.MTA);
            captureThread.IsBackground = false;
            captureThread.Start();
            captureThread.Join();
        }

        private static void CaptureLoopInternal(ClientManager manager)
        {
            IntPtr pMixFormat = IntPtr.Zero;
            IAudioClient audioClient = null;
            IAudioCaptureClient captureClient = null;

            try
            {
                var enumerator = (IMMDeviceEnumerator)new MMDeviceEnumeratorComObject();
                IMMDevice device;
                int hr = enumerator.GetDefaultAudioEndpoint(0, 1, out device); // eRender=0, eMultimedia=1
                if (hr != 0 || device == null)
                {
                    hr = enumerator.GetDefaultAudioEndpoint(0, 0, out device); // eConsole=0
                }
                if (hr != 0 || device == null)
                {
                    Console.WriteLine("[!] Nenhum dispositivo de saida de audio encontrado no Windows (HR=0x" + hr.ToString("X") + ").");
                    return;
                }

                Guid iidClient = IID_IAudioClient;
                object clientObj;
                hr = device.Activate(ref iidClient, 23, IntPtr.Zero, out clientObj);
                if (hr != 0 || clientObj == null)
                {
                    Console.WriteLine("[!] Falha ao activar IAudioClient (HR=0x" + hr.ToString("X") + ").");
                    return;
                }
                audioClient = (IAudioClient)clientObj;

                hr = audioClient.GetMixFormat(out pMixFormat);
                if (hr != 0 || pMixFormat == IntPtr.Zero)
                {
                    Console.WriteLine("[!] Falha ao ler formato de audio do Windows (HR=0x" + hr.ToString("X") + ").");
                    return;
                }

                ushort formatTag = (ushort)Marshal.ReadInt16(pMixFormat, 0);
                ushort srcChannels = (ushort)Marshal.ReadInt16(pMixFormat, 2);
                int srcRate = Marshal.ReadInt32(pMixFormat, 4);
                ushort blockAlign = (ushort)Marshal.ReadInt16(pMixFormat, 12);
                ushort bitsPerSample = (ushort)Marshal.ReadInt16(pMixFormat, 14);

                bool isFloat = (formatTag == 3);
                if (formatTag == 0xFFFE) // WAVE_FORMAT_EXTENSIBLE
                {
                    byte[] guidBytes = new byte[16];
                    Marshal.Copy(new IntPtr(pMixFormat.ToInt64() + 24), guidBytes, 0, 16);
                    var subFormat = new Guid(guidBytes);
                    isFloat = (subFormat == KSDATAFORMAT_SUBTYPE_IEEE_FLOAT);
                    if (!isFloat && subFormat != KSDATAFORMAT_SUBTYPE_PCM)
                    {
                        Console.WriteLine("[!] Formato de audio nao suportado: " + subFormat);
                        return;
                    }
                }

                // Buffer WASAPI de 100 ms em unidades de 100 ns
                hr = audioClient.Initialize(AUDCLNT_SHAREMODE_SHARED, AUDCLNT_STREAMFLAGS_LOOPBACK, 1000000L, 0L, pMixFormat, IntPtr.Zero);
                if (hr != 0)
                {
                    Console.WriteLine("[!] Falha ao inicializar captura WASAPI Loopback (HR=0x" + hr.ToString("X") + ").");
                    return;
                }

                Guid iidCapture = IID_IAudioCaptureClient;
                object captureObj;
                hr = audioClient.GetService(ref iidCapture, out captureObj);
                if (hr != 0 || captureObj == null)
                {
                    Console.WriteLine("[!] Falha ao obter IAudioCaptureClient (HR=0x" + hr.ToString("X") + ").");
                    return;
                }
                captureClient = (IAudioCaptureClient)captureObj;

                hr = audioClient.Start();
                if (hr != 0)
                {
                    Console.WriteLine("[!] Falha ao iniciar fluxo de captura (HR=0x" + hr.ToString("X") + ").");
                    return;
                }

                Console.WriteLine("[OK] Captura WASAPI Loopback activa (" + srcRate + " Hz, " + srcChannels + " ch, " + bitsPerSample + "-bit " + (isFloat ? "Float" : "PCM") + ").");
                Console.WriteLine("     Prima Ctrl+C para terminar.");

                byte[] outChunk = new byte[ChunkBytes];
                int outOffset = 0;
                double srcPos = 0.0;
                double step = (double)srcRate / (double)TargetSampleRate;
                float prevL = 0f;
                float prevR = 0f;
                bool hasPrev = false;

                byte[] silenceChunk = new byte[ChunkBytes];
                Stopwatch idleWatch = Stopwatch.StartNew();

                while (_running)
                {
                    uint nextPacketFrames = 0;
                    captureClient.GetNextPacketSize(out nextPacketFrames);

                    if (nextPacketFrames == 0)
                    {
                        if (idleWatch.ElapsedMilliseconds >= 20)
                        {
                            manager.Broadcast(silenceChunk);
                            idleWatch.Restart();
                        }
                        Thread.Sleep(5);
                        continue;
                    }

                    while (nextPacketFrames > 0 && _running)
                    {
                        IntPtr pData;
                        uint numFrames;
                        int flags;
                        ulong devPos;
                        ulong qpcPos;

                        hr = captureClient.GetBuffer(out pData, out numFrames, out flags, out devPos, out qpcPos);
                        if (hr != 0) break;

                        if (numFrames > 0)
                        {
                            idleWatch.Restart();
                            bool isSilentBuffer = (flags & AUDCLNT_BUFFERFLAGS_SILENT) != 0 || pData == IntPtr.Zero;

                            float[] leftBuf = new float[numFrames];
                            float[] rightBuf = new float[numFrames];

                            if (!isSilentBuffer)
                            {
                                int rawBytes = (int)numFrames * blockAlign;
                                byte[] raw = new byte[rawBytes];
                                Marshal.Copy(pData, raw, 0, rawBytes);
                                DecodeFrames(raw, (int)numFrames, srcChannels, bitsPerSample, isFloat, leftBuf, rightBuf);
                            }

                            ResampleAndSend(
                                leftBuf, rightBuf, (int)numFrames, srcRate,
                                step, ref srcPos, ref prevL, ref prevR, ref hasPrev,
                                outChunk, ref outOffset, manager
                            );
                        }

                        captureClient.ReleaseBuffer(numFrames);
                        captureClient.GetNextPacketSize(out nextPacketFrames);
                    }
                }
            }
            catch (Exception ex)
            {
                Console.WriteLine("[!] Erro na captura de audio: " + ex.Message);
            }
            finally
            {
                if (audioClient != null)
                {
                    try { audioClient.Stop(); } catch { }
                }
                if (pMixFormat != IntPtr.Zero)
                {
                    Marshal.FreeCoTaskMem(pMixFormat);
                }
            }
        }

        private static void DecodeFrames(
            byte[] raw, int frameCount, int srcChannels, int bitsPerSample, bool isFloat,
            float[] leftOut, float[] rightOut)
        {
            if (isFloat && bitsPerSample == 32)
            {
                float[] samples = new float[frameCount * srcChannels];
                Buffer.BlockCopy(raw, 0, samples, 0, raw.Length);
                for (int i = 0; i < frameCount; i++)
                {
                    int idx = i * srcChannels;
                    float l = samples[idx];
                    float r = (srcChannels >= 2) ? samples[idx + 1] : l;
                    leftOut[i] = l;
                    rightOut[i] = r;
                }
            }
            else if (!isFloat && bitsPerSample == 16)
            {
                short[] samples = new short[frameCount * srcChannels];
                Buffer.BlockCopy(raw, 0, samples, 0, raw.Length);
                for (int i = 0; i < frameCount; i++)
                {
                    int idx = i * srcChannels;
                    float l = samples[idx] / 32768.0f;
                    float r = (srcChannels >= 2) ? (samples[idx + 1] / 32768.0f) : l;
                    leftOut[i] = l;
                    rightOut[i] = r;
                }
            }
            else if (!isFloat && bitsPerSample == 24)
            {
                for (int i = 0; i < frameCount; i++)
                {
                    int byteBase = i * srcChannels * 3;
                    int sL = (sbyte)raw[byteBase + 2] << 16 | (raw[byteBase + 1] << 8) | raw[byteBase];
                    float l = sL / 8388608.0f;
                    float r = l;
                    if (srcChannels >= 2)
                    {
                        int byteR = byteBase + 3;
                        int sR = (sbyte)raw[byteR + 2] << 16 | (raw[byteR + 1] << 8) | raw[byteR];
                        r = sR / 8388608.0f;
                    }
                    leftOut[i] = l;
                    rightOut[i] = r;
                }
            }
            else if (!isFloat && bitsPerSample == 32)
            {
                int[] samples = new int[frameCount * srcChannels];
                Buffer.BlockCopy(raw, 0, samples, 0, raw.Length);
                for (int i = 0; i < frameCount; i++)
                {
                    int idx = i * srcChannels;
                    float l = samples[idx] / 2147483648.0f;
                    float r = (srcChannels >= 2) ? (samples[idx + 1] / 2147483648.0f) : l;
                    leftOut[i] = l;
                    rightOut[i] = r;
                }
            }
        }

        private static void ResampleAndSend(
            float[] leftBuf, float[] rightBuf, int frameCount, int srcRate,
            double step, ref double srcPos, ref float prevL, ref float prevR, ref bool hasPrev,
            byte[] outChunk, ref int outOffset, ClientManager manager)
        {
            if (srcRate == TargetSampleRate)
            {
                for (int i = 0; i < frameCount; i++)
                {
                    WriteStereoSample(leftBuf[i], rightBuf[i], outChunk, ref outOffset, manager);
                }
                return;
            }

            while (srcPos < frameCount)
            {
                int idx0 = (int)Math.Floor(srcPos);
                double frac = srcPos - idx0;
                float l0, r0, l1, r1;

                if (idx0 < 0)
                {
                    l0 = hasPrev ? prevL : leftBuf[0];
                    r0 = hasPrev ? prevR : rightBuf[0];
                    l1 = leftBuf[0];
                    r1 = rightBuf[0];
                }
                else
                {
                    l0 = leftBuf[idx0];
                    r0 = rightBuf[idx0];
                    int idx1 = idx0 + 1;
                    if (idx1 < frameCount)
                    {
                        l1 = leftBuf[idx1];
                        r1 = rightBuf[idx1];
                    }
                    else
                    {
                        l1 = l0;
                        r1 = r0;
                    }
                }

                float l = (float)(l0 + (l1 - l0) * frac);
                float r = (float)(r0 + (r1 - r0) * frac);
                WriteStereoSample(l, r, outChunk, ref outOffset, manager);
                srcPos += step;
            }

            srcPos -= frameCount;
            prevL = leftBuf[frameCount - 1];
            prevR = rightBuf[frameCount - 1];
            hasPrev = true;
        }

        private static void WriteStereoSample(float l, float r, byte[] outChunk, ref int outOffset, ClientManager manager)
        {
            if (l > 1.0f) l = 1.0f; else if (l < -1.0f) l = -1.0f;
            if (r > 1.0f) r = 1.0f; else if (r < -1.0f) r = -1.0f;

            short sl = (short)(l * 32767.0f);
            short sr = (short)(r * 32767.0f);

            outChunk[outOffset++] = (byte)(sl & 0xFF);
            outChunk[outOffset++] = (byte)((sl >> 8) & 0xFF);
            outChunk[outOffset++] = (byte)(sr & 0xFF);
            outChunk[outOffset++] = (byte)((sr >> 8) & 0xFF);

            if (outOffset >= ChunkBytes)
            {
                byte[] copy = new byte[ChunkBytes];
                Buffer.BlockCopy(outChunk, 0, copy, 0, ChunkBytes);
                manager.Broadcast(copy);
                outOffset = 0;
            }
        }
    }
}
'@

Add-Type -TypeDefinition $csharpCode -Language CSharp

$ips = [AudioBridgeWin.AudioBridgeServer]::GetLocalIPv4Addresses()

if ([string]::IsNullOrWhiteSpace($Connect)) {
    Write-Host ""
    Write-Host "==============================================================" -ForegroundColor Cyan
    Write-Host "  AudioBridge PC (Windows Nativo - Sem Instalacoes)" -ForegroundColor Cyan
    Write-Host "==============================================================" -ForegroundColor Cyan
    Write-Host ("  IP(s) deste PC : " + ($ips -join ", "))
    Write-Host "  Porta          : $Port"
    Write-Host ""
    Write-Host "  Como ligar:"
    Write-Host "   - [ENTER] Deixar este PC visivel (aba Canais ou Receptor > Computador)"
    Write-Host "   - OU escreva o IP do telemovel (mostrado em Receptor > Telemovel)"
    Write-Host "     para ligar directamente e evitar bloqueios da Firewall."
    Write-Host ""
    $resposta = Read-Host "IP do telemovel (ou prima ENTER para modo automatico)"
    if (-not [string]::IsNullOrWhiteSpace($resposta)) {
        $Connect = $resposta.Trim()
    }
}

Write-Host ""
if ([string]::IsNullOrWhiteSpace($Connect)) {
    Write-Host "[i] Modo Servidor activo -> No telemovel escolha '$Name' na aba Canais" -ForegroundColor Green
    Write-Host ("    ou use Receptor > Computador com o IP: " + ($ips -join " / ")) -ForegroundColor Green
} else {
    Write-Host "[i] Modo Directo -> No telemovel abra Receptor > Telemovel e prima Ouvir" -ForegroundColor Green
}
Write-Host ""

[AudioBridgeWin.AudioBridgeServer]::Run($Connect, $Port, $Name)
