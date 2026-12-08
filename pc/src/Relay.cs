// 폰 앱으로 보내기: 알림 JSON → 압축(deflate) → AES-256-GCM 암호화 → ntfy 서버의 비밀 토픽에 POST
// 중계 서버(기본 ntfy.sh)는 암호문만 보게 된다. 키는 PC 와 폰(QR 로 옮긴 페어링 코드)에만 있다.
using System.IO.Compression;
using System.Net.Http;
using System.Security.Cryptography;
using System.Text;
using ClaNotiNow.Core;

namespace ClaNotiNow;

public static class Relay
{
    const int MaxPacked = 2900;   // ntfy 메시지 한도 4096 바이트 안에 base64 가 들어가도록
    static readonly HttpClient Http = new() { Timeout = TimeSpan.FromSeconds(8) };

    static Relay() => Http.DefaultRequestHeaders.UserAgent.ParseAdd("ClaNotiNow/" + Program.Version);

    public static string Seal(Alert a, byte[] key)
    {
        // 너무 길면 전문(detail)부터 줄인다
        byte[] packed = Pack(a.ToJson());
        int cut = a.Detail?.Length ?? 0;
        while (packed.Length > MaxPacked && cut > 0)
        {
            cut = cut > 400 ? cut * 2 / 3 : 0;
            a.Detail = cut > 0 ? Composer.Cut(a.Detail, cut) : null;
            packed = Pack(a.ToJson());
        }
        if (packed.Length > MaxPacked) { a.Files = null; a.Body = Composer.Cut(a.Body, 300); packed = Pack(a.ToJson()); }

        byte[] nonce = RandomNumberGenerator.GetBytes(12), tag = new byte[16], ct = new byte[packed.Length];
        using (var gcm = new AesGcm(key, 16)) gcm.Encrypt(nonce, packed, ct, tag, Encoding.ASCII.GetBytes("cn1"));
        var all = new byte[12 + ct.Length + 16];
        nonce.CopyTo(all, 0); ct.CopyTo(all, 12); tag.CopyTo(all, 12 + ct.Length);
        return "cn1." + B64Url(all);
    }

    public static Alert Open(string msg, byte[] key)
    {
        if (!msg.StartsWith("cn1.")) throw new FormatException("ClaNotiNow 메시지가 아닙니다");
        byte[] all = FromB64Url(msg[4..]);
        byte[] nonce = all[..12], tag = all[^16..], ct = all[12..^16], pt = new byte[ct.Length];
        using (var gcm = new AesGcm(key, 16)) gcm.Decrypt(nonce, ct, tag, pt, Encoding.ASCII.GetBytes("cn1"));
        using var inf = new DeflateStream(new MemoryStream(pt), CompressionMode.Decompress);
        using var sr = new StreamReader(inf, Encoding.UTF8);
        return Alert.FromJson(sr.ReadToEnd());
    }

    static byte[] Pack(string json)
    {
        var ms = new MemoryStream();
        using (var d = new DeflateStream(ms, CompressionLevel.SmallestSize, true)) { var b = Encoding.UTF8.GetBytes(json); d.Write(b, 0, b.Length); }
        return ms.ToArray();
    }

    public static async Task<string> SendAsync(Alert a, Config c)
    {
        if (!c.Paired) return "페어링 안 됨";
        string url = c.Server.TrimEnd('/') + "/" + c.Topic;
        var body = new StringContent(Seal(a, c.KeyBytes), Encoding.ASCII, "text/plain");
        using var res = await Http.PostAsync(url, body);
        return res.IsSuccessStatusCode ? "보냄" : $"실패 HTTP {(int)res.StatusCode}";
    }

    public static string B64Url(byte[] b) => Convert.ToBase64String(b).TrimEnd('=').Replace('+', '-').Replace('/', '_');
    public static byte[] FromB64Url(string s)
    {
        s = s.Replace('-', '+').Replace('_', '/');
        return Convert.FromBase64String(s + new string('=', (4 - s.Length % 4) % 4));
    }
}
