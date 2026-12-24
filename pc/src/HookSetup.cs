// Claude Code 후크 설치 · 제거 (~/.claude/settings.json)
// 다른 설정 · 다른 후크는 건드리지 않고, 명령에 표시(marker)가 들어 있는 항목만 더하거나 뺀다. 바꾸기 전에 백업을 남긴다.
using System.Text.Json;
using System.Text.Json.Nodes;

namespace ClaNotiNow;

public static class HookSetup
{
    public static readonly string[] Events = { "Stop", "UserPromptSubmit", "Notification", "SessionEnd", "PreToolUse" };
    /// <summary>PreToolUse 는 질문 · 계획 승인 도구에만 (다른 도구마다 실행되지 않게)</summary>
    static string MatcherOf(string e) => e == "PreToolUse" ? "AskUserQuestion|ExitPlanMode" : null;

    /// <summary>marker 가 들어 있는 명령인가. 이 앱의 표시면 옛 이름(ClaNotiNow)으로 걸어 둔 것도 내 것</summary>
    static bool Ours(string command, string marker) => command != null && (command.Contains(marker, StringComparison.OrdinalIgnoreCase) || marker == Program.Marker && command.Contains("ClaNotiNow", StringComparison.OrdinalIgnoreCase));

    public static string SettingsPath =>
        Environment.GetEnvironmentVariable("CLANOTINOW_CLAUDE_SETTINGS") is { Length: > 0 } p ? p
        : Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.UserProfile), ".claude", "settings.json");

    /// <summary>marker 가 들어 있는 후크가 몇 개 이벤트에 걸려 있는지</summary>
    public static int Installed(string marker)
    {
        var root = LoadRoot();
        if (root?["hooks"] is not JsonObject hooks) return 0;
        return Events.Count(e => hooks[e] is JsonArray arr && arr.OfType<JsonObject>().Any(m => Has(m, marker)));
    }

    public static string InstalledCommand(string marker)
    {
        var root = LoadRoot();
        if (root?["hooks"]?["Stop"] is not JsonArray arr) return null;
        foreach (var m in arr.OfType<JsonObject>())
            if (m["hooks"] is JsonArray hs)
                foreach (var h in hs.OfType<JsonObject>())
                    if (h["command"]?.GetValue<string>() is { } c && Ours(c, marker)) return c;
        return null;
    }

    /// <summary>후크 설치 (이미 있으면 명령만 새로 바꿈). 돌려주는 값: 백업 파일 경로</summary>
    public static string Install(string command, string marker, string statusCommand = null, int timeoutSec = 20)
    {
        var root = LoadRoot() ?? new JsonObject();
        string backup = Backup();
        var hooks = root["hooks"] as JsonObject;
        if (hooks == null) { hooks = new JsonObject(); root["hooks"] = hooks; }
        foreach (var e in Events)
        {
            var arr = hooks[e] as JsonArray;
            if (arr == null) { arr = new JsonArray(); hooks[e] = arr; }
            RemoveOurs(arr, marker);
            var m = new JsonObject();
            if (MatcherOf(e) is { } mt) m["matcher"] = mt;
            m["hooks"] = new JsonArray(new JsonObject { ["type"] = "command", ["command"] = command, ["timeout"] = timeoutSec });
            arr.Add(m);
        }
        // 사용량은 statusline 입력으로만 들어온다. 다른 statusline 이 이미 있으면 건드리지 않는다
        StatusLineInstalled = false;
        if (statusCommand != null && StatusOf(root, marker) != "other")
        {
            root["statusLine"] = new JsonObject { ["type"] = "command", ["command"] = statusCommand, ["padding"] = 0 };
            StatusLineInstalled = true;
        }
        Save(root);
        return backup;
    }

    /// <summary>마지막 Install 에서 statusLine 도 설치했는지 (다른 statusline 이 있으면 false)</summary>
    public static bool StatusLineInstalled { get; private set; }

    /// <summary>"ours" · "other" · "none"</summary>
    public static string StatusLine(string marker) => StatusOf(LoadRoot(), marker);
    static string StatusOf(JsonObject root, string marker)
    {
        if (root?["statusLine"] is not JsonObject sl) return "none";
        return Ours(sl["command"]?.GetValue<string>(), marker) ? "ours" : "other";
    }

    public static string Uninstall(string marker)
    {
        var root = LoadRoot();
        if (root == null) return null;
        string backup = Backup();
        var hooks = root["hooks"] as JsonObject ?? new JsonObject();
        foreach (var e in Events)
        {
            if (hooks[e] is not JsonArray arr) continue;
            RemoveOurs(arr, marker);
            if (arr.Count == 0) hooks.Remove(e);
        }
        if (hooks.Count == 0) root.Remove("hooks");
        if (StatusOf(root, marker) == "ours") root.Remove("statusLine");
        Save(root);
        return backup;
    }

    static bool Has(JsonObject matcher, string marker) =>
        matcher["hooks"] is JsonArray hs && hs.OfType<JsonObject>().Any(h => Ours(h["command"]?.GetValue<string>(), marker));

    static void RemoveOurs(JsonArray arr, string marker)
    {
        for (int i = arr.Count - 1; i >= 0; i--)
        {
            if (arr[i] is not JsonObject m || m["hooks"] is not JsonArray hs) continue;
            for (int j = hs.Count - 1; j >= 0; j--)
                if (Ours(hs[j]?["command"]?.GetValue<string>(), marker)) hs.RemoveAt(j);
            if (hs.Count == 0) arr.RemoveAt(i);
        }
    }

    static JsonObject LoadRoot()
    {
        if (!File.Exists(SettingsPath)) return null;
        string text = File.ReadAllText(SettingsPath);
        if (string.IsNullOrWhiteSpace(text)) return new JsonObject();
        // 형식이 깨진 설정 파일은 덮어쓰지 않는다 (예외를 그대로 올림)
        return JsonNode.Parse(text, documentOptions: new JsonDocumentOptions { CommentHandling = JsonCommentHandling.Skip, AllowTrailingCommas = true }) as JsonObject
            ?? throw new FormatException("settings.json 이 JSON 객체가 아닙니다");
    }

    static string Backup()
    {
        if (!File.Exists(SettingsPath)) return null;
        string b = SettingsPath + $".clanotinow-{DateTime.Now:yyyyMMdd-HHmmss}.bak";
        File.Copy(SettingsPath, b, true);
        return b;
    }

    static void Save(JsonObject root)
    {
        Directory.CreateDirectory(Path.GetDirectoryName(SettingsPath)!);
        string tmp = SettingsPath + ".tmp";
        File.WriteAllText(tmp, root.ToJsonString(new JsonSerializerOptions { WriteIndented = true, Encoder = System.Text.Encodings.Web.JavaScriptEncoder.UnsafeRelaxedJsonEscaping }));
        File.Move(tmp, SettingsPath, true);
    }
}
