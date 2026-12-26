// 설정 (%APPDATA%\ClaNotiNow\config.json) · 기록 (%LOCALAPPDATA%\ClaNotiNow\log.txt)
//   포터블: 실행 파일 옆에 config.json 이 있으면 설정 · 기록을 모두 그 폴더에 둔다 (ReNow 와 같은 규칙)
using System.Security.Cryptography;
using System.Text.Json;
using System.Text.Json.Serialization;
using ClaNotiNow.Core;

namespace ClaNotiNow;

public sealed class Config
{
    public string Server { get; set; } = "https://ntfy.sh";
    public string Topic { get; set; }
    public string Key { get; set; }
    public string PcName { get; set; } = Environment.MachineName;
    public Rules Rules { get; set; } = new();
    /// <summary>실행 방식: installed · portable · decknow (null = 아직 고르지 않음)</summary>
    public string Mode { get; set; }
    /// <summary>창 테마: system · light · dark</summary>
    public string Theme { get; set; } = "system";
    /// <summary>하루 한 번 자동 업데이트 확인 끄기</summary>
    public bool NoAutoUpdate { get; set; }
    /// <summary>앱을 켤 때 부팅 애니메이션을 보지 않음</summary>
    public bool NoBootAnim { get; set; }
    /// <summary>업데이트한 뒤 다시 켜기</summary>
    [JsonPropertyName("update.relaunch")] public bool Relaunch { get; set; } = true;
    /// <summary>처음 설정 마법사를 본 적 있음 (중간에 닫아도 본 것으로 침)</summary>
    public bool SetupDone { get; set; }

    [JsonIgnore] public bool Paired => !string.IsNullOrEmpty(Topic) && !string.IsNullOrEmpty(Key);
    [JsonIgnore] public byte[] KeyBytes => Relay.FromB64Url(Key);

    /// <summary>실행 파일이 있는 폴더</summary>
    public static string ExeDir => Path.GetDirectoryName(Environment.ProcessPath ?? Application.ExecutablePath)!;
    /// <summary>실행 파일 옆에 config.json 이 있으면 포터블</summary>
    public static bool IsPortable => Environment.GetEnvironmentVariable("CLANOTINOW_HOME") is not { Length: > 0 } && File.Exists(Path.Combine(ExeDir, "config.json"));
    /// <summary>CLANOTINOW_HOME(시험용) 또는 포터블 폴더면 설정 · 상태를 모두 그 폴더에 둔다</summary>
    static string Home => Environment.GetEnvironmentVariable("CLANOTINOW_HOME") is { Length: > 0 } h ? h : IsPortable ? ExeDir : null;
    /// <summary>이름이 바뀌기 전(ClaNotiNow) 설정 · 기록은 처음 쓸 때 새 폴더로 옮김 (후크가 여러 개 겹쳐 돌아도 한 번만)</summary>
    public static string AppDataDir => _app ??= NowKit.TakeOver.Folder(Old(Environment.SpecialFolder.ApplicationData), New(Environment.SpecialFolder.ApplicationData));
    public static string LocalStateDir => _local ??= NowKit.TakeOver.Folder(Old(Environment.SpecialFolder.LocalApplicationData), New(Environment.SpecialFolder.LocalApplicationData));
    static string _app, _local;
    /// <summary>사용자 폴더. CLANOTINOW_TESTROOT(시험용)를 주면 그 아래의 가짜 폴더 (설치 · 이어받기 시험이 진짜 설치를 건드리지 않게)</summary>
    public static readonly string TestRoot = Environment.GetEnvironmentVariable("CLANOTINOW_TESTROOT") is { Length: > 0 } t ? t : null;
    public static string Folder(Environment.SpecialFolder r) => TestRoot != null ? Path.Combine(TestRoot, r.ToString()) : Environment.GetFolderPath(r);
    static string Old(Environment.SpecialFolder r) => Path.Combine(Folder(r), "ClaNotiNow");
    static string New(Environment.SpecialFolder r) => Path.Combine(Folder(r), "PingMen");
    /// <summary>이어받은 폴더들 (옛 자리, 새 자리)</summary>
    public static (string, string)[] Moved() => new[] { Environment.SpecialFolder.ApplicationData, Environment.SpecialFolder.LocalApplicationData }.Select(r => (Old(r), New(r))).ToArray();
    public static string Dir => Home ?? AppDataDir;
    public static string StateDir => Home ?? LocalStateDir;
    static string FilePath => Path.Combine(Dir, "config.json");
    static readonly JsonSerializerOptions Opt = new() { WriteIndented = true };

    public static Config Load()
    {
        var c = Read(FilePath, out bool busy);
        // 깨졌거나 비었으면 나란히 저장해 둔 것에서: 새로 시작하면 키가 바뀌어 폰을 다시 연결해야 함
        if (c == null && Read(FilePath + ".bak", out _) is { } b) { c = b; if (!busy) try { c.Save(); } catch { } }
        else if (c is { Paired: true } && !File.Exists(FilePath + ".bak")) try { Put(FilePath + ".bak", JsonSerializer.SerializeToUtf8Bytes(c, Opt)); } catch { }
        bool fresh = c == null; c ??= new Config();
        c.Rules ??= new Rules();
        if (!c.Paired) { c.NewKeys(); if (busy && fresh) c._busy = true; else c.Save(); }
        return c;
    }
    /// <summary>파일은 있는데 다른 프로그램이 잡고 있어 읽지 못했음: 새 키로 덮어쓰지 않음</summary>
    bool _busy;
    /// <summary>읽지 못하면 null. busy = 있는데 잡혀 있음 (여러 후크가 한꺼번에 돌므로 잠깐 기다려 다시 봄)</summary>
    static Config Read(string path, out bool busy)
    {
        busy = false;
        for (int i = 0; i < 20; i++)
            try
            {
                if (!File.Exists(path)) return null;
                using var s = new FileStream(path, FileMode.Open, FileAccess.Read, FileShare.ReadWrite | FileShare.Delete); using var r = new StreamReader(s);
                busy = false; var c = JsonSerializer.Deserialize<Config>(r.ReadToEnd(), Opt); return c;
            }
            catch (JsonException) { return null; }
            catch (Exception ex) when (ex is IOException or UnauthorizedAccessException) { busy = true; Thread.Sleep(50); }
        return null;
    }

    public void Save()
    {
        if (_busy) throw new IOException("config.json");
        SaveTo(Dir);
    }

    /// <summary>지정한 폴더의 config.json 으로 저장 (실행 방식을 바꿀 때: 키를 그대로 옮겨 폰을 다시 페어링하지 않게)</summary>
    public void SaveTo(string dir)
    {
        Directory.CreateDirectory(dir);
        string path = Path.Combine(dir, "config.json"); var b = JsonSerializer.SerializeToUtf8Bytes(this, Opt);
        Put(path, b); try { Put(path + ".bak", b); } catch (Exception ex) when (ex is IOException or UnauthorizedAccessException) { }
    }
    /// <summary>디스크까지 다 쓴 다음에 바꿔 끼움 (전원이 나가도 반쯤 쓴 파일이 남지 않게). 이름은 프로세스마다 다르게</summary>
    static void Put(string path, byte[] b)
    {
        string tmp = path + "." + Environment.ProcessId + ".tmp";
        try
        {
            using (var s = new FileStream(tmp, FileMode.Create, FileAccess.Write, FileShare.None)) { s.Write(b); s.Flush(true); }
            for (int i = 0; ; i++) try { File.Move(tmp, path, true); return; } catch (Exception ex) when (i < 20 && ex is IOException or UnauthorizedAccessException) { Thread.Sleep(50); }
        }
        finally { try { File.Delete(tmp); } catch { } }
    }

    /// <summary>새 비밀 토픽 + 새 암호 키. 기존 폰은 다시 페어링해야 한다</summary>
    public void NewKeys()
    {
        const string abc = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        Topic = "cnn_" + new string(RandomNumberGenerator.GetItems<char>(abc, 26));
        Key = Relay.B64Url(RandomNumberGenerator.GetBytes(32));
    }

    /// <summary>폰 앱이 QR 로 읽는 페어링 코드</summary>
    public string PairUri =>
        $"clanotinow://pair?v=1&s={Uri.EscapeDataString(Server)}&t={Topic}&k={Key}&n={Uri.EscapeDataString(PcName)}";
}

public static class Log
{
    static string FilePath => Path.Combine(Config.StateDir, "log.txt");
    public static void Write(string line)
    {
        try
        {
            Directory.CreateDirectory(Config.StateDir);
            if (File.Exists(FilePath) && new FileInfo(FilePath).Length > 256 * 1024)
                File.WriteAllLines(FilePath, File.ReadAllLines(FilePath).TakeLast(300));
            File.AppendAllText(FilePath, $"{DateTime.Now:MM-dd HH:mm:ss}  {line.Replace('\n', ' ')}\n");
        }
        catch { }
    }
    public static IEnumerable<string> Recent(int n)
    {
        try { return File.Exists(FilePath) ? File.ReadAllLines(FilePath).TakeLast(n).Reverse() : Array.Empty<string>(); }
        catch { return Array.Empty<string>(); }
    }
}
