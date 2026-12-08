// 설정 창: 페어링 QR · Claude Code 후크 설치 · 알림 규칙 · 테스트 · 최근 기록
using System.Diagnostics;
using System.Drawing;
using ClaNotiNow.Core;
using QRCoder;

namespace ClaNotiNow;

public sealed class MainForm : Form
{
    readonly Config _cfg = Config.Load();
    readonly PictureBox _qr = new() { Size = new Size(260, 260), SizeMode = PictureBoxSizeMode.Zoom, BackColor = Color.White };
    readonly Label _hookState = new() { AutoSize = true, MaximumSize = new Size(500, 0) };
    readonly ListBox _log = new() { Dock = DockStyle.Fill, IntegralHeight = false, HorizontalScrollbar = true };
    readonly RadioButton _all = new() { Text = "진행 중인 세션이 모두 끝났을 때 한 번 (묶어서)", AutoSize = true };
    readonly RadioButton _each = new() { Text = "세션 하나가 끝날 때마다", AutoSize = true };
    readonly CheckBox _perm = new() { Text = "권한 확인을 기다릴 때도 알림", AutoSize = true };
    readonly CheckBox _content = new() { Text = "요약 · 질문 내용을 알림에 넣기 (끄면 제목만)", AutoSize = true };
    readonly NumericUpDown _min = new() { Minimum = 0, Maximum = 3600, Width = 70 };
    readonly TextBox _server = new() { Width = 260 };
    readonly Label _upd = new() { AutoSize = true, MaximumSize = new Size(270, 0), Text = "지금 버전 " + Program.Version };
    readonly Button _updCheck = Btn("업데이트 확인", null);
    readonly Button _updGet = Btn("받아서 설치", null, primary: true);
    Updater.Release _rel;
    readonly Label _modeLabel = new() { AutoSize = true, MaximumSize = new Size(500, 0), Font = new Font("Malgun Gothic", 9.5f, FontStyle.Bold) };
    readonly Label _deckNote = new() { AutoSize = true, MaximumSize = new Size(500, 0), ForeColor = SystemColors.GrayText, Visible = false,
        Text = "DeckNow 플러그인으로 쓰는 중이라 아래 규칙 · 테스트는 DeckNow 앱 › 설정 › 실험실 › Claude Code 알림에서 고릅니다." };
    readonly CheckBox _themeSys = new() { Text = "시스템 테마 따라가기", AutoSize = true, Margin = new Padding(3, 6, 10, 3) };
    readonly RadioButton _themeDark = new() { Text = "다크", AutoSize = true, Margin = new Padding(3, 6, 3, 3) };
    readonly RadioButton _themeLight = new() { Text = "라이트", AutoSize = true, Margin = new Padding(3, 6, 3, 3) };
    readonly Button _test;
    /// <summary>테마를 바꿔서 창을 다시 열어야 함 (Program.Main 이 새 테마로 다시 연다)</summary>
    public bool RestartRequested { get; private set; }
    static Color Accent => Application.IsDarkModeEnabled ? Color.FromArgb(0x5C, 0xC9, 0x8B) : Color.FromArgb(0x2E, 0x8B, 0x57);
    static Color Bad => Application.IsDarkModeEnabled ? Color.FromArgb(0xFF, 0x80, 0x80) : Color.Firebrick;

    public MainForm()
    {
        Text = "ClaNotiNow " + Program.Version;
        Font = new Font("Malgun Gothic", 9.5f);
        ClientSize = new Size(860, 760);
        MinimumSize = new Size(800, 640);
        StartPosition = FormStartPosition.CenterScreen;
        try { Icon = Icon.ExtractAssociatedIcon(Application.ExecutablePath); } catch { }

        var root = new TableLayoutPanel { Dock = DockStyle.Fill, ColumnCount = 2, RowCount = 3, Padding = new Padding(14) };
        root.ColumnStyles.Add(new ColumnStyle(SizeType.Absolute, 290));
        root.ColumnStyles.Add(new ColumnStyle(SizeType.Percent, 100));
        root.RowStyles.Add(new RowStyle(SizeType.AutoSize));
        root.RowStyles.Add(new RowStyle(SizeType.AutoSize));
        root.RowStyles.Add(new RowStyle(SizeType.Percent, 100));
        Controls.Add(root);

        var head = new Label
        {
            Text = "Claude Code 가 일을 마치면 폰으로 알려 줍니다. 무엇을 어떻게 끝냈는지, 남은 질문 · 후속 작업이 있는지도 함께 보냅니다.",
            AutoSize = true, MaximumSize = new Size(780, 0), Margin = new Padding(0, 0, 0, 10),
        };
        root.Controls.Add(head, 0, 0); root.SetColumnSpan(head, 2);

        // ── 왼쪽: 페어링
        var left = new FlowLayoutPanel { FlowDirection = FlowDirection.TopDown, AutoSize = true, WrapContents = false };
        left.Controls.Add(Title("1. 폰 연결"));
        left.Controls.Add(new Label { Text = "폰에 ClaNotiNow 앱을 설치하고 'QR 찍기'로 이 코드를 찍으세요.", AutoSize = true, MaximumSize = new Size(270, 0) });
        left.Controls.Add(_qr);
        var pairBtns = new FlowLayoutPanel { AutoSize = true };
        pairBtns.Controls.Add(Btn("코드 복사", (_, _) => { Clipboard.SetText(_cfg.PairUri); Toast("페어링 코드를 복사했습니다. 폰 앱의 '코드 붙여넣기'에 넣으세요."); }));
        pairBtns.Controls.Add(Btn("새 키 만들기", (_, _) =>
        {
            if (MessageBox.Show(this, "새 비밀 주소와 암호 키를 만듭니다. 이미 연결한 폰은 다시 QR 을 찍어야 합니다.", "ClaNotiNow", MessageBoxButtons.OKCancel) != DialogResult.OK) return;
            _cfg.NewKeys(); _cfg.Save(); DrawQr();
        }));
        left.Controls.Add(pairBtns);
        left.Controls.Add(new Label
        {
            Text = "알림은 PC 에서 암호화(AES-256-GCM)되어 중계 서버를 거쳐 폰에서만 풀립니다. 서버는 내용을 읽을 수 없습니다.",
            AutoSize = true, MaximumSize = new Size(270, 0), ForeColor = SystemColors.GrayText, Margin = new Padding(3, 8, 3, 3),
        });
        left.Controls.Add(Title("업데이트"));
        left.Controls.Add(_upd);
        var updBtns = new FlowLayoutPanel { AutoSize = true };
        updBtns.Controls.Add(_updCheck); updBtns.Controls.Add(_updGet);
        left.Controls.Add(updBtns);
        _updCheck.Click += async (_, _) => await CheckUpdate(true);
        _updGet.Click += async (_, _) => await GetUpdate();
        _updGet.Visible = false;
        root.Controls.Add(left, 0, 1);

        // ── 오른쪽: 후크 · 규칙 · 테스트
        var right = new FlowLayoutPanel { FlowDirection = FlowDirection.TopDown, AutoSize = true, WrapContents = false };
        right.Controls.Add(Title("2. Claude Code 에 연결"));
        var modeRow = new FlowLayoutPanel { AutoSize = true };
        modeRow.Controls.Add(_modeLabel);
        modeRow.Controls.Add(Btn("실행 방식 바꾸기", async (_, _) => await ChooseMode(false)));
        right.Controls.Add(modeRow);
        right.Controls.Add(_hookState);
        var hookBtns = new FlowLayoutPanel { AutoSize = true };
        hookBtns.Controls.Add(Btn("후크 설치", async (_, _) => await InstallHook(), primary: true));
        hookBtns.Controls.Add(Btn("후크 제거", (_, _) => RemoveHook()));
        hookBtns.Controls.Add(Btn("settings.json 열기", (_, _) => { if (File.Exists(HookSetup.SettingsPath)) Process.Start("explorer.exe", $"/select,\"{HookSetup.SettingsPath}\""); }));
        right.Controls.Add(hookBtns);

        right.Controls.Add(Title("3. 언제 알릴까요"));
        right.Controls.Add(_deckNote);
        right.Controls.Add(_all); right.Controls.Add(_each);
        right.Controls.Add(new Label { Text = "질문이 있거나 답을 기다리면 다른 세션이 돌고 있어도 바로 알립니다.", AutoSize = true, ForeColor = SystemColors.GrayText, Margin = new Padding(20, 0, 3, 4) });
        var minRow = new FlowLayoutPanel { AutoSize = true };
        minRow.Controls.Add(new Label { Text = "이보다 짧은 작업은 알리지 않기 (초)", AutoSize = true, Margin = new Padding(3, 6, 3, 3) });
        minRow.Controls.Add(_min);
        right.Controls.Add(minRow);
        right.Controls.Add(_perm); right.Controls.Add(_content);
        var srvRow = new FlowLayoutPanel { AutoSize = true };
        srvRow.Controls.Add(new Label { Text = "중계 서버", AutoSize = true, Margin = new Padding(3, 6, 3, 3) });
        srvRow.Controls.Add(_server);
        right.Controls.Add(srvRow);
        var themeRow = new FlowLayoutPanel { AutoSize = true };
        themeRow.Controls.Add(new Label { Text = "창 테마", AutoSize = true, Margin = new Padding(3, 6, 10, 3) });
        themeRow.Controls.Add(_themeSys); themeRow.Controls.Add(_themeDark); themeRow.Controls.Add(_themeLight);
        right.Controls.Add(themeRow);
        right.Controls.Add(_test = Btn("테스트 알림 보내기", async (s, _) =>
        {
            var b = (Button)s; b.Enabled = false;
            try { string r = await Relay.SendAsync(Program.TestAlert(), _cfg); Log.Write("test  " + r); Toast(r == "보냄" ? "테스트 알림을 보냈습니다." : r); }
            catch (Exception ex) { Log.Write("test  오류 " + ex.Message); Toast("보내지 못했습니다: " + ex.Message); }
            finally { b.Enabled = true; RefreshLog(); }
        }, primary: true));
        root.Controls.Add(right, 1, 1);

        // ── 아래: 기록
        var logBox = new GroupBox { Text = "최근 기록", Dock = DockStyle.Fill, Padding = new Padding(8) };
        logBox.Controls.Add(_log);
        root.Controls.Add(logBox, 0, 2); root.SetColumnSpan(logBox, 2);

        // 값 채우고 바뀌면 저장
        var r = _cfg.Rules;
        _all.Checked = r.Mode != "each"; _each.Checked = r.Mode == "each";
        _perm.Checked = r.PermissionAlerts; _content.Checked = r.IncludeContent; _min.Value = Math.Clamp(r.MinSeconds, 0, 3600);
        _server.Text = _cfg.Server;
        _themeSys.Checked = _cfg.Theme is not ("dark" or "light");
        _themeDark.Checked = _cfg.Theme == "dark" || (_themeSys.Checked && Application.SystemColorMode == SystemColorMode.Dark);
        _themeLight.Checked = !_themeDark.Checked;
        _themeDark.Enabled = _themeLight.Enabled = !_themeSys.Checked;
        _themeSys.CheckedChanged += (_, _) => { _themeDark.Enabled = _themeLight.Enabled = !_themeSys.Checked; SetTheme(); };
        _themeDark.CheckedChanged += (_, _) => { if (_themeDark.Checked) SetTheme(); };
        _themeLight.CheckedChanged += (_, _) => { if (_themeLight.Checked) SetTheme(); };
        _all.CheckedChanged += (_, _) => SaveRules();
        _perm.CheckedChanged += (_, _) => SaveRules();
        _content.CheckedChanged += (_, _) => SaveRules();
        _min.ValueChanged += (_, _) => SaveRules();
        _server.Leave += (_, _) =>
        {
            string s = _server.Text.Trim().TrimEnd('/');
            if (!Uri.TryCreate(s, UriKind.Absolute, out var u) || (u.Scheme != "https" && u.Scheme != "http")) { _server.Text = _cfg.Server; return; }
            if (s == _cfg.Server) return;
            _cfg.Server = s; _cfg.Save(); DrawQr();
            Toast("서버를 바꿨습니다. 폰에서 QR 을 다시 찍어 주세요.");
        };

        DrawQr(); RefreshHook(); RefreshLog();
        var timer = new System.Windows.Forms.Timer { Interval = 3000 };
        timer.Tick += (_, _) => RefreshLog();
        timer.Start();
        Shown += async (_, _) =>
        {
            if (RunMode.Current(_cfg) == null) await ChooseMode(true);
            if (Updater.Due()) await CheckUpdate(false);
        };
    }

    void SetTheme()
    {
        string t = _themeSys.Checked ? "system" : _themeDark.Checked ? "dark" : "light";
        if (t == _cfg.Theme) return;
        _cfg.Theme = t; _cfg.Save();
        RestartRequested = true;
        BeginInvoke(Close);   // Program.Main 이 새 테마로 창을 다시 연다
    }

    async Task ChooseMode(bool firstRun)
    {
        using var f = new ModeForm(RunMode.Current(_cfg) ?? RunMode.Installed, firstRun);
        if (f.ShowDialog(this) != DialogResult.OK || f.Choice == null) return;
        await ApplyMode(f.Choice);
    }

    async Task ApplyMode(string m)
    {
        try
        {
            string backup;
            if (m == RunMode.DeckNow)
            {
                string st = await RunMode.ProbeDeckNow();
                if (st != "ok")
                {
                    Toast(st == "off"
                        ? "이 PC 에서 DeckNow 가 켜져 있지 않습니다. DeckNow 를 켜고 다시 고르세요."
                        : "이 PC 의 DeckNow 에는 아직 ClaNotiNow 플러그인이 없습니다. DeckNow 를 최신 버전으로 업데이트한 뒤 다시 고르세요.");
                    return;
                }
                backup = RunMode.ToDeckNow(_cfg);
                Toast("DeckNow 플러그인으로 바꿨습니다. DeckNow 앱 › 설정 › 실험실 › 'Claude Code 알림'을 켜 두세요. 새로 시작하는 Claude Code 세션부터 적용됩니다." + Backup(backup));
            }
            else if (m == RunMode.Portable)
            {
                backup = RunMode.ToPortable(_cfg);
                Toast($"포터블로 바꿨습니다. 설정은 {Config.ExeDir} 에 있습니다. 새로 시작하는 Claude Code 세션부터 적용됩니다." + StatusNote() + Backup(backup));
            }
            else
            {
                bool elsewhere = !string.Equals(Path.GetFullPath(Environment.ProcessPath ?? Application.ExecutablePath), Program.InstallPath, StringComparison.OrdinalIgnoreCase);
                backup = RunMode.ToInstalled(_cfg);
                Toast("설치했습니다. 시작 메뉴에 ClaNotiNow 가 생겼고, 새로 시작하는 Claude Code 세션부터 알림이 옵니다." + StatusNote() + Backup(backup)
                    + (elsewhere ? "\n\n설치된 ClaNotiNow 로 창을 다시 엽니다. 지금 이 exe 는 지워도 됩니다." : ""));
                if (elsewhere) { System.Diagnostics.Process.Start(new ProcessStartInfo(Program.InstallPath) { UseShellExecute = false }); Close(); return; }
            }
        }
        catch (Exception ex) { Toast("바꾸지 못했습니다: " + ex.Message); }
        RefreshHook(); RefreshLog();
    }

    static string Backup(string b) => b != null ? $"\n\n이전 설정 백업: {b}" : "";
    static string StatusNote() => HookSetup.StatusLineInstalled ? "" : "\n\n이미 다른 statusLine 이 있어서 사용량 알림용 statusLine 은 설치하지 않았습니다.";

    async Task CheckUpdate(bool manual)
    {
        _updCheck.Enabled = false; _upd.ForeColor = SystemColors.ControlText;
        _upd.Text = "확인 중…";
        var r = await Updater.LatestAsync();
        _updCheck.Enabled = true;
        if (r.Error != null)
        {
            _upd.Text = $"지금 버전 {Program.Version}" + (manual ? "\n확인하지 못했습니다: " + r.Error : "");
            return;
        }
        Updater.MarkChecked(r.VerText);
        _rel = r;
        if (r.Newer)
        {
            _upd.ForeColor = Accent;
            _upd.Text = $"새 버전 {r.VerText} 이 나왔습니다 (지금 {Program.Version})" + (r.ExeUrl == null ? "\n릴리스에 실행 파일이 없어 사이트에서 받아 주세요." : "");
            _updGet.Visible = true;
            _updGet.Text = r.ExeUrl != null ? "받아서 설치" : "릴리스 열기";
        }
        else { _upd.Text = $"지금 버전 {Program.Version} · 최신입니다"; _updGet.Visible = false; }
    }

    async Task GetUpdate()
    {
        if (_rel == null) return;
        if (_rel.ExeUrl == null) { Process.Start(new ProcessStartInfo(_rel.Url) { UseShellExecute = true }); return; }
        _updGet.Enabled = _updCheck.Enabled = false;
        try
        {
            string path = await Updater.DownloadAsync(_rel, new Progress<int>(p => _upd.Text = $"새 버전 {_rel.VerText} 받는 중… {p}%"));
            _upd.Text = "설치하는 중… 창이 잠깐 닫혔다가 다시 열립니다.";
            Log.Write($"업데이트 {_rel.VerText} 받음");
            Updater.Launch(path);
            Close();
        }
        catch (Exception ex)
        {
            _upd.Text = "받지 못했습니다: " + ex.Message;
            _updGet.Enabled = _updCheck.Enabled = true;
        }
    }

    void SaveRules()
    {
        _cfg.Rules.Mode = _each.Checked ? "each" : "all";
        _cfg.Rules.PermissionAlerts = _perm.Checked;
        _cfg.Rules.IncludeContent = _content.Checked;
        _cfg.Rules.MinSeconds = (int)_min.Value;
        _cfg.Save();
    }

    void DrawQr()
    {
        using var gen = new QRCodeGenerator();
        using var data = gen.CreateQrCode(_cfg.PairUri, QRCodeGenerator.ECCLevel.M);
        var png = new PngByteQRCode(data).GetGraphic(8);
        _qr.Image?.Dispose();
        _qr.Image = Image.FromStream(new MemoryStream(png));
    }

    void RefreshHook()
    {
        string mode = RunMode.Current(_cfg);
        bool deck = mode == RunMode.DeckNow;
        _modeLabel.Text = "실행 방식: " + RunMode.Label(mode) + (mode == RunMode.Portable ? $" ({Config.ExeDir})" : "");
        _deckNote.Visible = deck;
        foreach (Control c in new Control[] { _all, _each, _perm, _content, _min, _server, _test }) c.Enabled = !deck;

        string marker = deck ? RunMode.DeckMarker : Program.Marker;
        int n = HookSetup.Installed(marker);
        string cmd = HookSetup.InstalledCommand(marker);
        bool stale = !deck && mode != null && cmd != null && !cmd.Contains(RunMode.HookExe(mode).Replace('\\', '/'), StringComparison.OrdinalIgnoreCase);
        _hookState.ForeColor = n == HookSetup.Events.Length && !stale ? Accent : Bad;
        _hookState.Text = n == 0 ? "아직 연결하지 않았습니다. '후크 설치'를 누르세요. (다음에 여는 Claude Code 세션부터 적용)"
            : stale ? "후크가 다른 위치의 ClaNotiNow 를 가리킵니다. '후크 설치'를 다시 누르세요."
            : n < HookSetup.Events.Length ? $"후크 일부만 있습니다 ({n}/{HookSetup.Events.Length}). '후크 설치'를 다시 누르세요."
            : (deck ? "연결됨: DeckNow 로 작업 끝 · 질문 · 권한 확인" : "연결됨: 작업 끝 · 질문 · 권한 확인 후크")
              + (HookSetup.StatusLine(marker) switch { "ours" => " + 사용량(statusLine)", "other" => " (다른 statusLine 이 있어 사용량 알림은 꺼짐)", _ => " (사용량용 statusLine 없음)" });
        if (deck) return;
        var u = UsageWatch.Last(Config.StateDir);
        _hookState.Text += "\n마지막 사용량: " + (u == null ? "아직 받은 적 없음 (Claude Code 가 statusline 을 실행하면 기록됩니다)"
            : $"{UsageWatch.Line(u)} · {DateTimeOffset.FromUnixTimeSeconds(u.At).ToLocalTime():M/d HH:mm} 기록");
    }

    /// <summary>'후크 설치': 지금 실행 방식대로 후크를 다시 건다 (방식을 아직 안 골랐으면 고르게 함)</summary>
    async Task InstallHook()
    {
        string m = RunMode.Current(_cfg);
        if (m == null) await ChooseMode(true); else await ApplyMode(m);
    }

    void RemoveHook()
    {
        try
        {
            string backup = HookSetup.Uninstall(Program.Marker);
            Log.Write("후크 제거" + (backup != null ? " (백업 " + Path.GetFileName(backup) + ")" : ""));
            Toast("후크를 제거했습니다.");
        }
        catch (Exception ex) { Toast("제거하지 못했습니다: " + ex.Message); }
        RefreshHook(); RefreshLog();
    }

    void RefreshLog()
    {
        var lines = Log.Recent(200).ToArray();
        if (_log.Items.Count == lines.Length && (lines.Length == 0 || (string)_log.Items[0] == lines[0])) return;
        _log.BeginUpdate(); _log.Items.Clear(); _log.Items.AddRange(lines); _log.EndUpdate();
    }

    void Toast(string msg) => MessageBox.Show(this, msg, "ClaNotiNow");

    static Label Title(string t) => new() { Text = t, AutoSize = true, Font = new Font("Malgun Gothic", 11f, FontStyle.Bold), ForeColor = Accent, Margin = new Padding(3, 10, 3, 4) };

    static Button Btn(string text, EventHandler click, bool primary = false)
    {
        var b = new Button { Text = text, AutoSize = true, Padding = new Padding(8, 3, 8, 3), FlatStyle = FlatStyle.System };
        if (primary) b.Font = new Font("Malgun Gothic", 9.5f, FontStyle.Bold);
        if (click != null) b.Click += click;
        return b;
    }
}
