// 설정 (%APPDATA%\ClaNotiNow\config.json) · 기록 (%LOCALAPPDATA%\ClaNotiNow\log.txt)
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

    [JsonIgnore] public bool Paired => !string.IsNullOrEmpty(Topic) && !string.IsNullOrEmpty(Key);
    [JsonIgnore] public byte[] KeyBytes => Relay.FromB64Url(Key);

    /// <summary>CLANOTINOW_HOME 을 주면 설정 · 상태를 모두 그 폴더에 둔다 (포터블 · 시험용)</summary>
    static string Home => Environment.GetEnvironmentVariable("CLANOTINOW_HOME") is { Length: > 0 } h ? h : null;
    public static string Dir => Home ?? Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "ClaNotiNow");
    public static string StateDir => Home ?? Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "ClaNotiNow");
    static string FilePath => Path.Combine(Dir, "config.json");
    static readonly JsonSerializerOptions Opt = new() { WriteIndented = true };

    public static Config Load()
    {
        Config c = null;
        try { if (File.Exists(FilePath)) c = JsonSerializer.Deserialize<Config>(File.ReadAllText(FilePath), Opt); } catch { }
        c ??= new Config();
        c.Rules ??= new Rules();
        if (!c.Paired) { c.NewKeys(); c.Save(); }
        return c;
    }

    public void Save()
    {
        Directory.CreateDirectory(Dir);
        string tmp = FilePath + ".tmp";
        File.WriteAllText(tmp, JsonSerializer.Serialize(this, Opt));
        File.Move(tmp, FilePath, true);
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
