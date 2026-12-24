// 설정 창 — ReNow · DeckNow 와 같은 모양: 왼쪽 내비게이션 · 카드 페이지 · 아래 상태 줄
//   홈(상태 · 사용량 · 기록) · 폰 연결(QR) · Claude Code(실행 방식 · 후크) · 알림 규칙 · 테마 · 정보 · 업데이트
using System.Diagnostics;
using System.Drawing;
using System.Drawing.Drawing2D;
using ClaNotiNow.Core;
using Microsoft.Win32;
using QRCoder;

namespace ClaNotiNow;

public sealed class MainForm : Form
{
    readonly Config _cfg = Config.Load();
    static Pal P => Pal.Cur;
    /// <summary>테마를 바꿔서 창을 다시 열어야 함 (Program.Main 이 새 테마로 다시 연다)</summary>
    public bool RestartRequested { get; private set; }

    readonly Panel _side = new() { Dock = DockStyle.Left, Width = 214 };
    readonly Panel _bottom = new() { Dock = DockStyle.Bottom, Height = 56 };
    readonly Panel _content = new() { Dock = DockStyle.Fill };
    readonly List<(string key, NavItem nav, FlowLayoutPanel page)> _pages = new();
    string _cur;

    // 상태 표시
    string _sideUsage = "", _sideBase = "";
    readonly Label _sideStatus = new() { AutoSize = false, Dock = DockStyle.Bottom, Height = 76, Padding = new Padding(16, 0, 8, 14), TextAlign = ContentAlignment.BottomLeft, Font = Pal.Small };
    readonly Label _bottomText = new() { AutoSize = false, TextAlign = ContentAlignment.MiddleLeft, Font = Pal.Body };
    readonly FlatButton _test = new("테스트 알림 보내기", FlatButton.Kind.Primary, Ui.GSend);
    Label _homeSub, _homeHook, _hookState, _modeLabel, _modeDesc, _deckNote, _usageNote, _fiveL, _weekL;
    Meter _five, _week;
    readonly PictureBox _qr = new() { SizeMode = PictureBoxSizeMode.Zoom, BackColor = Color.White };
    readonly ListBox _log = new() { IntegralHeight = false, Height = 210, BorderStyle = BorderStyle.None, HorizontalScrollbar = true, Margin = new Padding(0, 4, 0, 0) };
    Radio _all, _each;
    readonly TextBox _allDoneText = new() { MaxLength = Rules.AllDoneMax, Width = 420, BorderStyle = BorderStyle.FixedSingle };
    Switch _allDone, _perm, _content2, _usageSw, _themeAuto, _updAuto;
    bool _syncing;
    readonly NumericUpDown _min = new() { Minimum = 0, Maximum = 3600, Width = 80, BorderStyle = BorderStyle.FixedSingle };
    readonly TextBox _server = new() { Width = 320, BorderStyle = BorderStyle.FixedSingle };
    ThemeTile _tileLight, _tileDark;
    FlatButton _updCheck;

    public MainForm()
    {
        NoFlicker.CloakUntilPainted(this);   // 처음 뜰 때 검은 화면 · 반쯤 그린 모습 안 보이게
        Text = "PingMen";
        Font = Pal.Body;
        ClientSize = new Size(1000, 720);
        MinimumSize = new Size(860, 600);
        StartPosition = FormStartPosition.CenterScreen;
        BackColor = P.Window; ForeColor = P.Text;
        try { Icon = Icon.ExtractAssociatedIcon(Application.ExecutablePath); } catch { }

        // 도킹: 나중에 넣은 것이 먼저 자리를 잡는다 → 왼쪽 메뉴가 세로 전체, 아래 줄은 내용 아래만
        Controls.Add(_content); Controls.Add(_bottom); Controls.Add(_side);
        BuildSide(); BuildBottom();

        AddPage("home", Ui.GHome, "홈", BuildHome);
        AddPage("phone", Ui.GPhone, "폰 연결", BuildPhone);
        AddPage("claude", Ui.GCode, "Claude Code", BuildClaude);
        AddPage("rules", Ui.GBell, "알림 규칙", BuildRules);
        AddSeparator();
        AddPage("theme", Ui.GTheme, "테마", BuildTheme);
        AddPage("about", Ui.GInfo, "정보 · 업데이트", BuildAbout);
        ShowPage(Program.ReopenPage ?? "home");
        Program.ReopenPage = null;

        DrawQr(); RefreshHook(); RefreshLog();
        var timer = new System.Windows.Forms.Timer { Interval = 3000 };
        timer.Tick += (_, _) => { RefreshLog(); RefreshUsage(); };
        timer.Start();
        SystemEvents.UserPreferenceChanged += OnSystemTheme;
        FormClosed += (_, _) => SystemEvents.UserPreferenceChanged -= OnSystemTheme;
        NowBoot.Load = () => !_cfg.NoBootAnim; NowBoot.Save = v => { _cfg.NoBootAnim = !v; _cfg.Save(); };
        Shown += (_, _) => NowBoot.Play(this);
        Shown += async (_, _) =>
        {
            if (!_cfg.SetupDone)
            {
                // 1.5.0 전부터 쓰던 사람(실행 방식을 이미 고름)에게는 업데이트 뒤 마법사를 띄우지 않는다
                if (RunMode.Current(_cfg) != null) { _cfg.SetupDone = true; _cfg.Save(); }
                else { await RunSetup(true); if (IsDisposed || !Visible) return; }
            }
            if (Updater.Due() && _updAuto.Checked) await CheckUpdate(false);
        };
    }

    protected override void OnHandleCreated(EventArgs e) { base.OnHandleCreated(e); Pal.DarkTitle(Handle, P.Dark); }

    // ───────────────────────── 틀 ─────────────────────────
    readonly FlowLayoutPanel _nav = new() { FlowDirection = FlowDirection.TopDown, WrapContents = false, Dock = DockStyle.Fill, Padding = new Padding(12, 16, 12, 0) };

    void BuildSide()
    {
        _side.BackColor = P.Sidebar;
        _side.Paint += (_, e) => { using var pen = new Pen(P.Border); e.Graphics.DrawLine(pen, _side.Width - 1, 0, _side.Width - 1, _side.Height); };
        _nav.BackColor = P.Sidebar;
        _sideStatus.BackColor = P.Sidebar;
        _side.Controls.Add(_nav); _side.Controls.Add(_sideStatus);
    }

    void BuildBottom()
    {
        _bottom.BackColor = P.Surface;
        _bottom.Paint += (_, e) => { using var pen = new Pen(P.Border); e.Graphics.DrawLine(pen, 0, 0, _bottom.Width, 0); };
        _bottomText.ForeColor = P.SubText; _bottomText.BackColor = P.Surface;
        _test.BackColor = P.Surface;
        _bottom.Controls.Add(_bottomText); _bottom.Controls.Add(_test);
        _bottom.Resize += (_, _) =>
        {
            _test.Location = new Point(_bottom.Width - _test.Width - 22, (_bottom.Height - _test.Height) / 2);
            _bottomText.SetBounds(24, 1, Math.Max(50, _test.Left - 34), _bottom.Height - 1);   // 위 테두리 선을 가리지 않게
        };
        _test.Click += async (_, _) => await SendTest();
    }

    void AddSeparator() => _nav.Controls.Add(new Panel { Height = 1, Width = 178, BackColor = P.Border, Margin = new Padding(6, 6, 6, 10) });

    void AddPage(string key, string glyph, string title, Action<FlowLayoutPanel> build)
    {
        var nav = new NavItem(glyph, title) { Width = 188 };
        nav.Click += (_, _) => ShowPage(key);
        _nav.Controls.Add(nav);
        var page = new FlowLayoutPanel
        {
            Dock = DockStyle.Fill, FlowDirection = FlowDirection.TopDown, WrapContents = false, AutoScroll = true,
            Padding = new Padding(28, 22, 28, 12), BackColor = P.Window, Visible = false,
        };
        if (key != "home")
        {
            page.Controls.Add(Ui.Text(title, Pal.Huge, P.Text, new Padding(0, 0, 0, 2)));
            page.Controls.Add(Ui.Sub(PageSub(key), new Padding(2, 0, 0, 14)));
        }
        build(page);
        page.Resize += (_, _) => FitPage(page);
        _content.Controls.Add(page);
        _pages.Add((key, nav, page));
    }

    static string PageSub(string key) => key switch
    {
        "phone" => "폰 앱과 이 PC 를 QR 로 한 번 연결합니다",
        "claude" => "실행 방식과 Claude Code 후크",
        "rules" => "언제 · 무엇을 알릴지",
        "theme" => "Rewynd · TapDeck 과 같은 심플 라이트 · 심플 다크",
        "about" => "버전 · 업데이트 · 링크",
        _ => "",
    };

    static void FitPage(FlowLayoutPanel page)
    {
        int w = page.Width - page.Padding.Horizontal - SystemInformation.VerticalScrollBarWidth - 4;   // 세로 스크롤바 자리를 늘 빼 두어 가로 스크롤바가 생기지 않게
        if (w < 200) return;
        page.SuspendLayout();
        foreach (Control c in page.Controls)
            if (c is Card card) card.FitWidth(w);
            else if (c is Label l) l.MaximumSize = new Size(w, 0);
        page.ResumeLayout();
    }

    // 그리기를 멈춘 채 페이지를 바꾸고 한 번에 그림
    public void ShowPage(string key) => NoFlicker.Freeze(this, () => ShowPageCore(key));
    void ShowPageCore(string key)
    {
        if (!_pages.Any(p => p.key == key)) key = "home";
        _cur = key;
        foreach (var (k, nav, page) in _pages)
        {
            nav.Selected = k == key;
            page.Visible = k == key;
            if (k == key) { FitPage(page); page.BringToFront(); }
        }
    }

    static Card Card(FlowLayoutPanel page, string title = null, string sub = null) { var c = new Card(title, sub); page.Controls.Add(c); return c; }

    // ───────────────────────── 페이지 ─────────────────────────
    void BuildHome(FlowLayoutPanel page)
    {
        // 머리 카드: 아이콘 · 이름 · 버전 · 바로가기 버튼 (ReNow 홈과 같은 자리)
        var head = Card(page);
        var top = new Panel { Height = 76, Width = 620, BackColor = P.Surface, Margin = new Padding(0, 0, 0, 8) };
        var icon = new PictureBox { Size = new Size(64, 64), Location = new Point(0, 4), SizeMode = PictureBoxSizeMode.Zoom, BackColor = P.Surface, Image = AppIcon() };
        var name = Ui.Text("PingMen", Pal.Huge, P.Text); name.Location = new Point(80, 2);
        _homeSub = Ui.Sub(""); _homeSub.Location = new Point(82, 46);
        top.Controls.AddRange(new Control[] { icon, name, _homeSub });
        head.Add(top);
        head.Add(new Row(
            Btn("테스트 알림", async (_, _) => await SendTest(), FlatButton.Kind.Primary, Ui.GSend),
            Btn("폰 연결", (_, _) => ShowPage("phone"), glyph: Ui.GPhone),
            Btn("실행 방식 바꾸기", async (_, _) => await ChooseMode(false), glyph: Ui.GSwap),
            Btn("업데이트 확인", async (_, _) => await CheckUpdate(true), glyph: Ui.GSync)));

        var st = Card(page, "Claude Code 연결");
        _homeHook = st.Add(Ui.Text("", Pal.Bold));
        st.Add(Ui.Sub("작업이 끝나거나 · 질문 · 권한 확인을 기다리면 폰으로 알립니다. 새로 여는 Claude Code 세션부터 적용됩니다."));

        var us = Card(page, "Claude 사용량");
        _fiveL = us.Add(Ui.Text("5시간"));
        _five = us.Add(new Meter());
        _weekL = us.Add(Ui.Text("주간"));
        _week = us.Add(new Meter());
        _usageNote = us.Add(Ui.Sub(""));

        var lg = Card(page, "최근 기록");
        _log.BackColor = P.Surface2; _log.ForeColor = P.Text; _log.Font = Pal.Small;
        lg.Add(_log);
    }

    void BuildPhone(FlowLayoutPanel page)
    {
        var c = Card(page, "QR 로 연결", "폰에 PingMen 앱을 설치하고 'QR 찍기'로 이 코드를 찍으세요. (또는 '코드 복사' → 폰의 '코드 붙여넣기')");
        var frame = new Panel { Size = new Size(256, 256), BackColor = Color.White, Margin = new Padding(0, 4, 0, 8), Padding = new Padding(8) };
        _qr.Dock = DockStyle.Fill;
        frame.Controls.Add(_qr);
        c.Add(frame);
        c.Add(new Row(
            Btn("코드 복사", (_, _) => { Clipboard.SetText(_cfg.PairUri); Toast("페어링 코드를 복사했습니다. 폰 앱의 '코드 붙여넣기'에 넣으세요."); }, glyph: Ui.GCopy),
            Btn("새 키 만들기", (_, _) =>
            {
                if (MessageBox.Show(this, "새 비밀 주소와 암호 키를 만듭니다. 이미 연결한 폰은 다시 QR 을 찍어야 합니다.", "PingMen", MessageBoxButtons.OKCancel) != DialogResult.OK) return;
                _cfg.NewKeys(); _cfg.Save(); DrawQr();
            }, glyph: Ui.GKey)));
        var s = Card(page, "보안");
        s.Add(Ui.Sub("알림은 이 PC 에서 암호화(AES-256-GCM)되어 중계 서버를 거쳐 폰에서만 풀립니다. 서버는 무작위 주소와 암호문만 봅니다. QR 이 다른 사람에게 보였다면 '새 키 만들기'를 누르세요."));
        var a = Card(page, "폰 앱 받기", "Android 8.0 이상. 릴리스에서 PingMen-<버전>.apk 를 받아 설치합니다. 폰 앱도 스스로 업데이트를 확인합니다.");
        a.Add(new Row(Btn("다운로드 페이지", (_, _) => Open(Updater.ReleasesUrl + "/latest"), glyph: Ui.GDownload)));
    }

    void BuildClaude(FlowLayoutPanel page)
    {
        var m = Card(page, "실행 방식");
        _modeLabel = m.Add(Ui.Text("", Pal.Bold));
        _modeDesc = m.Add(Ui.Sub(""));
        m.Add(new Row(Btn("실행 방식 바꾸기", async (_, _) => await ChooseMode(false), glyph: Ui.GSwap)));

        var h = Card(page, "Claude Code 후크", "Claude Code 의 사용자 설정(~/.claude/settings.json)에 후크와 사용량용 statusLine 을 넣습니다. 다른 설정은 그대로 두고, 바꾸기 전에 백업합니다.");
        _hookState = h.Add(Ui.Text("", Pal.Bold));
        h.Add(new Row(
            Btn("후크 설치", async (_, _) => await InstallHook(), FlatButton.Kind.Primary, Ui.GLink),
            Btn("후크 제거", (_, _) => RemoveHook(), glyph: Ui.GDelete),
            Btn("settings.json 열기", (_, _) => { if (File.Exists(HookSetup.SettingsPath)) Process.Start("explorer.exe", $"/select,\"{HookSetup.SettingsPath}\""); }, glyph: Ui.GFolder)));
    }

    void BuildRules(FlowLayoutPanel page)
    {
        var c = Card(page, "언제 알릴까요");
        _deckNote = c.Add(Ui.Text("TapDeck 플러그인으로 쓰는 중이라 규칙 · 테스트는 TapDeck 앱 › 설정 › 실험실 › Claude Code 알림에서 고릅니다.", Pal.Body, P.Warn));
        _all = c.Add(new Radio("모든 세션이 끝났을 때 한 번", "진행 중인 세션이 모두 끝나면 세션별 요약을 묶어서 한 번 보냅니다."));
        _each = c.Add(new Radio("세션 하나가 끝날 때마다", "세션마다 따로 보냅니다."));
        c.Add(Ui.Sub("질문이 있거나 답을 기다리면 다른 세션이 돌고 있어도 바로 알립니다.", new Padding(0, 2, 0, 8)));
        c.Add(new Row(Ui.Text("이보다 짧은 작업은 알리지 않기 (초)", m: new Padding(0, 8, 10, 0)), Ui.Input(_min)));
        _perm = c.Add(new Switch("권한 확인을 기다릴 때도 알림", "명령 실행 허락을 기다릴 때"));
        _usageSw = c.Add(new Switch("사용량 경고", "5시간 · 주간 사용량이 80 · 90 · 99 · 100% 를 넘을 때 (터미널 Claude Code 의 statusline 으로 받음)"));
        _content2 = c.Add(new Switch("요약 · 질문 내용을 알림에 넣기", "끄면 세션 이름과 종류만 보냅니다"));

        var d = Card(page, "모든 작업이 끝났을 때", "진행 중인 세션도, 뒤에서 도는 에이전트도 없으면 아래 글을 알림 제목으로 띄웁니다. 무엇을 했는지는 그 아래에 그대로 나옵니다.");
        _allDone = d.Add(new Switch("정해 둔 글로 알리기", "끄면 '작업 완료 · 세션 이름'으로 알립니다"));
        d.Add(Ui.Input(_allDoneText));
        d.Add(new Row(Btn("저장", (_, _) => SaveAllDone(true), FlatButton.Kind.Primary), Btn("기본 문구로", (_, _) => { _allDoneText.Text = Rules.AllDoneDefault; SaveAllDone(true); }), _allDoneTest = Btn("폰으로 보내 보기", async (_, _) => await TestAllDone())));

        var s = Card(page, "중계 서버", "기본은 공개 ntfy.sh. 직접 운영하는 ntfy 서버로 바꿀 수 있습니다. 바꾸면 폰에서 QR 을 다시 찍어야 합니다.");
        s.Add(Ui.Input(_server));

        SyncRulesUi();
        _allDone.CheckedChanged += (_, _) => { _allDoneText.Enabled = _allDone.Checked; SaveRules(); };
        _allDoneText.Leave += (_, _) => SaveAllDone(false);
        _all.CheckedChanged += (_, _) => SaveRules();
        _perm.CheckedChanged += (_, _) => SaveRules();
        _usageSw.CheckedChanged += (_, _) => SaveRules();
        _content2.CheckedChanged += (_, _) => SaveRules();
        _min.ValueChanged += (_, _) => SaveRules();
        _server.Leave += (_, _) =>
        {
            string v = _server.Text.Trim().TrimEnd('/');
            if (!Uri.TryCreate(v, UriKind.Absolute, out var u) || (u.Scheme != "https" && u.Scheme != "http")) { _server.Text = _cfg.Server; return; }
            if (v == _cfg.Server) return;
            _cfg.Server = v; _cfg.Save(); DrawQr();
            Toast("서버를 바꿨습니다. 폰에서 QR 을 다시 찍어 주세요.");
        };
    }

    void BuildTheme(FlowLayoutPanel page)
    {
        var c = Card(page, "창 테마", "누르면 바로 바뀝니다. 폰 앱도 설정 › 화면 테마에서 같은 방식으로 고릅니다.");
        _themeAuto = c.Add(new Switch("Windows 밝은/어두운 모드 따라가기 (자동)", "지금 Windows: " + (Pal.SystemDark() ? "어두움" : "밝음")));
        _tileLight = new ThemeTile("심플 라이트", "깔끔한 평면 · 라이트", Pal.Light);
        _tileDark = new ThemeTile("심플 다크", "깔끔한 평면 · 다크", Pal.DarkPal);
        c.Add(new Row(_tileLight, _tileDark));
        _themeAuto.Checked = _cfg.Theme is not ("dark" or "light");
        _tileLight.Selected = !P.Dark; _tileDark.Selected = P.Dark;
        _themeAuto.CheckedChanged += (_, _) => SetTheme(_themeAuto.Checked ? "system" : P.Dark ? "dark" : "light");
        _tileLight.Click += (_, _) => SetTheme("light");
        _tileDark.Click += (_, _) => SetTheme("dark");

        var b = Card(page, "시작 화면", null);
        var boot = b.Add(new Switch("부팅 애니메이션", "앱을 켤 때 부팅 애니메이션 보기"));
        boot.Checked = NowBoot.Wanted;
        boot.CheckedChanged += (_, _) => NowBoot.Wanted = boot.Checked;
    }

    void BuildAbout(FlowLayoutPanel page)
    {
        var v = Card(page, "업데이트");
        v.Add(Ui.Text("지금 버전 " + Program.Version, Pal.Bold));
        v.Add(Ui.Sub("새 버전을 PingMen 안에서 바로 받아 설치합니다."));
        _updCheck = Btn("업데이트 확인", async (_, _) => await CheckUpdate(true), glyph: Ui.GSync);
        v.Add(new Row(_updCheck));
        _updAuto = v.Add(new Switch("하루 한 번 자동으로 확인", "창을 열 때 새 버전이 있는지 봅니다"));
        var again = v.Add(new Switch("업데이트한 뒤 다시 켜기", "끄면 새 버전으로 바꾸기만 하고 이 창은 열지 않습니다"));
        again.Checked = _cfg.Relaunch; again.CheckedChanged += (_, _) => { _cfg.Relaunch = again.Checked; _cfg.Save(); };
        _updAuto.Checked = !_cfg.NoAutoUpdate;
        _updAuto.CheckedChanged += (_, _) => { _cfg.NoAutoUpdate = !_updAuto.Checked; _cfg.Save(); };

        var w = Card(page, "처음 설정", "처음 켤 때 나온 안내를 다시 엽니다: 테마 · 실행 방식 · 알림 규칙 · 폰 연결 · 업데이트 · 실험실 안내.");
        w.Add(new Row(Btn("처음 설정 다시", async (_, _) => await RunSetup(false), glyph: Ui.GSync)));

        var a = Card(page, "PingMen", "Claude Code 가 일을 마치면 폰으로 알림. MIT 라이선스 · AI(Claude Code)로 만들었습니다. Anthropic 의 공식 앱이 아닙니다.");
        a.Add(new Row(
            Btn("웹사이트", (_, _) => Open("https://kgy9948.github.io/PingMen/"), glyph: Ui.GGlobe),
            Btn("GitHub", (_, _) => Open("https://github.com/" + Updater.Repo), glyph: Ui.GLink),
            Btn("기록 폴더", (_, _) => Process.Start("explorer.exe", $"\"{Config.StateDir}\""), glyph: Ui.GFolder)));
        a.Add(new Row(
            Btn("버그 리포트", (_, _) => NamuLabs.SupportCore.ShowBugReport(this, new NamuLabs.SupportInfo
            {
                App = "PingMen", Version = Updater.Current.ToString(3), ReportDir = Path.Combine(Config.StateDir, "reports"),
                Files = { Path.Combine(Config.StateDir, "log.txt"), Path.Combine(Config.StateDir, "log.old.txt") },
                English = !System.Globalization.CultureInfo.CurrentUICulture.Name.StartsWith("ko"), Dark = Pal.Cur.Dark, Accent = P.Accent
            })),
            Btn("이메일", (_, _) => NamuLabs.SupportCore.OpenEmail()),
            Btn("X", (_, _) => NamuLabs.SupportCore.OpenX()),
            Btn("후원", (_, _) => NamuLabs.SupportCore.OpenDonate())));
    }

    // ───────────────────────── 동작 ─────────────────────────
    static FlatButton Btn(string text, EventHandler click, FlatButton.Kind kind = FlatButton.Kind.Normal, string glyph = null)
    {
        var b = new FlatButton(text, kind, glyph);
        if (click != null) b.Click += click;
        return b;
    }

    static Image AppIcon()
    {
        try
        {
            using var s = typeof(MainForm).Assembly.GetManifestResourceStream("icon.png");
            if (s != null) return new Bitmap(s);
        }
        catch { }
        try { return Icon.ExtractAssociatedIcon(Application.ExecutablePath)?.ToBitmap(); } catch { return null; }
    }

    static void Open(string url) { try { Process.Start(new ProcessStartInfo(url) { UseShellExecute = true }); } catch { } }

    void OnSystemTheme(object s, UserPreferenceChangedEventArgs e)
    {
        if (_cfg.Theme is "dark" or "light" || Pal.SystemDark() == P.Dark || !IsHandleCreated) return;
        BeginInvoke(() => { RestartRequested = true; Program.ReopenPage = _cur; Close(); });   // Windows 모드가 바뀌면 새 색으로 다시 연다
    }

    void SetTheme(string t)
    {
        _cfg.Theme = t; _cfg.Save();
        if (Pal.For(t).Dark == P.Dark)
        {
            // 색은 그대로 (자동 ↔ 같은 쪽 고정): 표시만 맞춤
            if (_themeAuto.Checked != (t == "system")) _themeAuto.Checked = t == "system";
            return;
        }
        RestartRequested = true;
        Program.ReopenPage = _cur;
        BeginInvoke(Close);
    }

    async Task SendTest()
    {
        if (RunMode.Current(_cfg) == RunMode.DeckNow) { Toast("TapDeck 플러그인으로 쓰는 중입니다. TapDeck 앱 › 설정 › 실험실 › Claude Code 알림의 '테스트 알림'을 쓰세요."); return; }
        _test.Enabled = false;
        try { string r = await Relay.SendAsync(Program.TestAlert(), _cfg); Log.Write("test  " + r); Toast(r == "보냄" ? "테스트 알림을 보냈습니다." : r); }
        catch (Exception ex) { Log.Write("test  오류 " + ex.Message); Toast("보내지 못했습니다: " + ex.Message); }
        finally { _test.Enabled = true; RefreshLog(); }
    }

    /// <summary>설정 값 → 규칙 페이지 (처음 설정 마법사가 바꾼 뒤에도)</summary>
    void SyncRulesUi()
    {
        _syncing = true;
        var r = _cfg.Rules;
        _all.Checked = r.Mode != "each"; _each.Checked = r.Mode == "each";
        _perm.Checked = r.PermissionAlerts; _usageSw.Checked = r.UsageAlerts; _content2.Checked = r.IncludeContent; _min.Value = Math.Clamp(r.MinSeconds, 0, 3600);
        _allDone.Checked = _allDoneText.Enabled = r.AllDoneAlert; _allDoneText.Text = r.AllDoneTitle();
        _server.Text = _cfg.Server;
        _syncing = false;
    }

    void SaveRules()
    {
        if (_syncing) return;
        _cfg.Rules.UsageAlerts = _usageSw.Checked;
        _cfg.Rules.Mode = _each.Checked ? "each" : "all";
        _cfg.Rules.PermissionAlerts = _perm.Checked;
        _cfg.Rules.IncludeContent = _content2.Checked;
        _cfg.Rules.AllDoneAlert = _allDone.Checked;
        _cfg.Rules.MinSeconds = (int)_min.Value;
        _cfg.Save();
    }

    FlatButton _allDoneTest;
    void SaveAllDone(bool tell)
    {
        _cfg.Rules.AllDoneText = _allDoneText.Text; _cfg.Rules.AllDoneText = _allDoneText.Text = _cfg.Rules.AllDoneTitle(); _cfg.Save();
        if (tell) Toast("저장했습니다: " + _cfg.Rules.AllDoneText);
    }
    async Task TestAllDone()
    {
        SaveAllDone(false); _allDoneTest.Enabled = false;
        try { string r = await Relay.SendAsync(Composer.AllDoneNow(_cfg.Rules, "보내 보기입니다. 실제로는 여기에 세션별 요약이 나옵니다."), _cfg); Log.Write("test  " + r); Toast(r == "보냄" ? "폰으로 보냈습니다" : r); }
        finally { _allDoneTest.Enabled = true; RefreshLog(); }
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
        _modeLabel.Text = "지금: " + RunMode.Label(mode);
        _modeDesc.Text = mode switch
        {
            RunMode.Installed => $"설치 위치 {Path.GetDirectoryName(Program.InstallPath)} · 시작 메뉴 · '설정 › 앱'에서 제거",
            RunMode.Portable => $"설정 · 기록이 {Config.ExeDir} 에 있습니다. exe 를 옮기면 '후크 설치'를 다시 누르세요.",
            RunMode.DeckNow => "이 PC 의 TapDeck 이 알림을 보냅니다 (TapDeck 앱 › 설정 › 실험실 › Claude Code 알림).",
            _ => "설치형 · 포터블 · TapDeck 플러그인 중에서 고르세요.",
        };
        _deckNote.Visible = deck;
        foreach (Control c in new Control[] { _all, _each, _allDone, _allDoneText, _allDoneTest, _perm, _usageSw, _content2, _min, _server }) c.Enabled = !deck;

        string marker = deck ? RunMode.DeckMarker : Program.Marker;
        int n = HookSetup.Installed(marker);
        string cmd = HookSetup.InstalledCommand(marker);
        bool stale = !deck && mode != null && cmd != null && !cmd.Contains(RunMode.HookExe(mode).Replace('\\', '/'), StringComparison.OrdinalIgnoreCase);
        bool ok = n == HookSetup.Events.Length && !stale;
        string sl = HookSetup.StatusLine(marker) switch { "ours" => " + 사용량(statusLine)", "other" => " · 다른 statusLine 이 있어 사용량 알림은 꺼짐", _ => " · 사용량용 statusLine 없음" };
        string text = n == 0 ? "○ 아직 연결하지 않았습니다. 'Claude Code' 에서 '후크 설치'를 누르세요."
            : stale ? "○ 후크가 다른 위치의 PingMen 을 가리킵니다. '후크 설치'를 다시 누르세요."
            : n < HookSetup.Events.Length ? $"○ 후크 일부만 있습니다 ({n}/{HookSetup.Events.Length}). '후크 설치'를 다시 누르세요."
            : (deck ? "● 연결됨 · TapDeck 으로 보냄" : "● 연결됨 · 작업 끝 · 질문 · 권한 확인") + sl;
        foreach (var l in new[] { _hookState, _homeHook }) { l.Text = text; l.ForeColor = ok ? P.Good : P.Danger; }
        _sideBase = (ok ? "● 후크 연결됨" : "○ 후크 연결 필요") + "\n" + RunMode.Label(mode) + " · v" + Program.Version;
        _sideStatus.ForeColor = ok ? P.Good : P.Danger;
        _homeSub.Text = $"Claude Code 완료 알림 · v{Program.Version} · {RunMode.Label(mode)} · PC {_cfg.PcName}";
        RefreshUsage();
    }

    void RefreshUsage()
    {
        var u = UsageWatch.Last(Config.StateDir);
        long now = DateTimeOffset.UtcNow.ToUnixTimeSeconds();
        // 초기화 시각이 지났으면 그 창은 0% 로 봄 (새 값은 다음 statusline 에서)
        static bool Gone(UsageWindow w, long now) => w != null && w.Reset > 0 && w.Reset <= now;
        static string Fmt(UsageWindow w, long now)
        {
            if (w == null) return "—";
            if (Gone(w, now)) return "0%  ·  초기화됨";
            if (w.Reset <= 0) return $"{w.Pct:0}%";
            var at = DateTimeOffset.FromUnixTimeSeconds(w.Reset).ToLocalTime();
            string when = at.Date == DateTime.Today ? at.ToString("HH:mm") : at.ToString("M'/'d (ddd) HH:mm");
            return $"{w.Pct:0}%  ·  초기화까지 {Composer.Duration((int)(w.Reset - now))} ({when})";
        }
        _fiveL.Text = "5시간  " + Fmt(u?.Five, now); _five.Pct = Gone(u?.Five, now) ? 0 : u?.Five?.Pct ?? 0;
        _weekL.Text = "주간  " + Fmt(u?.Week, now); _week.Pct = Gone(u?.Week, now) ? 0 : u?.Week?.Pct ?? 0;
        _usageNote.Text = u == null ? "아직 받은 적 없음 — 사용량은 Claude Code 의 statusline 으로만 들어옵니다. 터미널에서 claude 를 실행하면 기록됩니다 (Claude 데스크톱 앱의 Code 탭은 statusline 을 실행하지 않습니다)."
            : $"{DateTimeOffset.FromUnixTimeSeconds(u.At).ToLocalTime():M'/'d HH:mm} 기준" + (now - u.At > 3 * 3600 ? " (오래됨 — 터미널의 claude 를 쓰면 새로 받음)" : "") + " · 80 · 90 · 99 · 100% 에서 폰으로 경고";
        _sideUsage = u == null ? "" : $"\n5시간 {(Gone(u.Five, now) ? 0 : u.Five?.Pct ?? 0):0}% · 주간 {(Gone(u.Week, now) ? 0 : u.Week?.Pct ?? 0):0}%";
        _sideStatus.Text = _sideBase + _sideUsage;
        bool deck = RunMode.Current(_cfg) == RunMode.DeckNow;
        string hook = HookSetup.Installed(deck ? RunMode.DeckMarker : Program.Marker) == HookSetup.Events.Length ? "후크 연결됨" : "후크 연결 필요";
        _bottomText.Text = hook + (u != null ? " · " + UsageWatch.Line(u) : "") + $" · {_cfg.PcName}";
    }

    /// <summary>처음 설정 마법사. 바꾼 값은 닫을 때 저장 (중간에 닫아도 '본 것'), 실행 방식은 '시작하기'일 때만 적용, 테마가 바뀌면 창을 새 색으로 다시 연다</summary>
    async Task RunSetup(bool firstRun)
    {
        string mode = RunMode.Current(_cfg);
        string server = _cfg.Server;
        bool wasDark = P.Dark;
        using (var f = new SetupForm(_cfg, mode, firstRun))
        {
            f.ShowDialog(this);
            _cfg.SetupDone = true; _cfg.Save();
            SyncRulesUi();
            _updAuto.Checked = !_cfg.NoAutoUpdate;
            if (_cfg.Server != server) DrawQr();
            if (f.Finished && f.ModeChoice != mode) await ApplyMode(f.ModeChoice);
        }
        if (IsDisposed || !Visible) return;   // 설치형으로 옮겨 새 창을 연 경우
        RefreshHook();
        if (Pal.For(_cfg.Theme).Dark != wasDark) { RestartRequested = true; Program.ReopenPage = _cur; Close(); }
        else if (_themeAuto.Checked != (_cfg.Theme == "system")) _themeAuto.Checked = _cfg.Theme == "system";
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
                        ? "이 PC 에서 TapDeck 이 켜져 있지 않습니다. TapDeck 을 켜고 다시 고르세요."
                        : "이 PC 의 TapDeck 에는 아직 PingMen 플러그인이 없습니다. TapDeck 을 최신 버전으로 업데이트한 뒤 다시 고르세요.");
                    return;
                }
                backup = RunMode.ToDeckNow(_cfg);
                Toast("TapDeck 플러그인으로 바꿨습니다. TapDeck 앱 › 설정 › 실험실 › 'Claude Code 알림'을 켜 두세요. 새로 시작하는 Claude Code 세션부터 적용됩니다." + Backup(backup));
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
                Toast("설치했습니다. 시작 메뉴에 PingMen 이 생겼고, 새로 시작하는 Claude Code 세션부터 알림이 옵니다." + StatusNote() + Backup(backup)
                    + (elsewhere ? "\n\n설치된 PingMen 으로 창을 다시 엽니다. 지금 이 exe 는 지워도 됩니다." : ""));
                if (elsewhere) { Process.Start(new ProcessStartInfo(Program.InstallPath) { UseShellExecute = false }); Close(); return; }
            }
        }
        catch (Exception ex) { Toast("바꾸지 못했습니다: " + ex.Message); }
        RefreshHook(); RefreshLog();
    }

    static string Backup(string b) => b != null ? $"\n\n이전 설정 백업: {b}" : "";
    static string StatusNote() => HookSetup.StatusLineInstalled ? "" : "\n\n이미 다른 statusLine 이 있어서 사용량 알림용 statusLine 은 설치하지 않았습니다.";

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
            string backup = HookSetup.Uninstall(RunMode.Current(_cfg) == RunMode.DeckNow ? RunMode.DeckMarker : Program.Marker);
            Log.Write("후크 제거" + (backup != null ? " (백업 " + Path.GetFileName(backup) + ")" : ""));
            Toast("후크를 제거했습니다.");
        }
        catch (Exception ex) { Toast("제거하지 못했습니다: " + ex.Message); }
        RefreshHook(); RefreshLog();
    }

    /// <summary>manual = 업데이트 창을 바로 엶 · 아니면 조용히 확인해 새 버전이 있을 때만 엶</summary>
    async Task CheckUpdate(bool manual)
    {
        var info = UpdateInfo();
        if (manual) { NamuLabs.UpdateCore.Show(this, info); return; }
        var r = await NamuLabs.UpdateCore.Latest(info);
        if (r.Error != null || IsDisposed) return;
        Updater.MarkChecked(r.VerText);
        if (r.Ver > Updater.Current) NamuLabs.UpdateCore.Show(this, info, r);
    }

    NamuLabs.UpdateInfo UpdateInfo()
    {
        bool en = !System.Globalization.CultureInfo.CurrentUICulture.Name.StartsWith("ko");
        return new()
        {
            App = "PingMen", Version = Updater.Current.ToString(3), English = en, Dark = P.Dark, Accent = P.Accent, Font = Pal.Body,
            Note = en ? "Alerts from Claude Code pause for a few seconds while it installs. Your phone stays paired, and hooks and settings are kept. Update the phone app separately on the phone."
                : "설치하는 몇 초 동안 Claude Code 알림이 멈춥니다. 연결한 폰 · 후크 · 설정은 그대로라 QR 을 다시 찍지 않아도 됩니다. 폰 앱은 폰에서 따로 업데이트하세요.",
            Asset = n => n.EndsWith(".exe", StringComparison.OrdinalIgnoreCase), Apply = Updater.Launch, Quit = Close, Relaunch = _cfg.Relaunch
        };
    }

    void RefreshLog()
    {
        var lines = Log.Recent(200).ToArray();
        if (_log.Items.Count == lines.Length && (lines.Length == 0 || (string)_log.Items[0] == lines[0])) return;
        _log.BeginUpdate(); _log.Items.Clear(); _log.Items.AddRange(lines); _log.EndUpdate();
        if (_homeHook != null) RefreshHook();
    }

    void Toast(string msg) => MessageBox.Show(this, msg, "PingMen");
}

/// <summary>테마 미리보기 타일 (DeckNow 테마 페이지와 같은 작은 창 그림)</summary>
public sealed class ThemeTile : Control
{
    readonly Pal _p; readonly string _desc; bool _sel, _hover;
    public bool Selected { get => _sel; set { _sel = value; Invalidate(); } }
    public ThemeTile(string name, string desc, Pal p)
    {
        SetStyle(ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer | ControlStyles.UserPaint, true);
        Text = name; _desc = desc; _p = p; Size = new Size(220, 176); Cursor = Cursors.Hand; Margin = new Padding(0, 6, 16, 4);
    }
    protected override void OnMouseEnter(EventArgs e) { _hover = true; Invalidate(); base.OnMouseEnter(e); }
    protected override void OnMouseLeave(EventArgs e) { _hover = false; Invalidate(); base.OnMouseLeave(e); }
    protected override void OnPaint(PaintEventArgs e)
    {
        var g = e.Graphics; g.SmoothingMode = SmoothingMode.AntiAlias; var cur = Pal.Cur;
        g.Clear(cur.Surface);
        var win = new RectangleF(1, 1, Width - 3, 118);
        using (var path = Pal.Round(win, 10))
        {
            using (var b = new SolidBrush(_p.Window)) g.FillPath(b, path);
            g.SetClip(path);
            using (var b = new SolidBrush(_p.Sidebar)) g.FillRectangle(b, win.X, win.Y, 56, win.Height);
            using (var sel = Pal.Round(new RectangleF(8, 22, 40, 10), 3)) using (var b = new SolidBrush(_p.SidebarSel)) g.FillPath(b, sel);
            using (var b = new SolidBrush(Color.FromArgb(70, _p.SidebarText))) for (int i = 0; i < 3; i++) g.FillRectangle(b, 12, 42 + i * 14, 30, 4);
            var card = new RectangleF(68, 18, win.Width - 80, 86);
            using (var cp = Pal.Round(card, 8))
            {
                using (var b = new SolidBrush(_p.Surface)) g.FillPath(b, cp);
                if (!_p.Dark) using (var pen = new Pen(_p.Border)) g.DrawPath(pen, cp);
            }
            using (var b = new SolidBrush(Color.FromArgb(200, _p.Text))) g.FillRectangle(b, card.X + 10, card.Y + 12, 70, 5);
            using (var b = new SolidBrush(Color.FromArgb(110, _p.SubText))) g.FillRectangle(b, card.X + 10, card.Y + 24, 96, 4);
            using (var b = new SolidBrush(_p.Accent))
            using (var b1 = Pal.Round(new RectangleF(card.X + 10, card.Bottom - 26, 52, 14), 5))
            using (var b2 = Pal.Round(new RectangleF(card.X + 68, card.Bottom - 26, 22, 14), 5)) { g.FillPath(b, b1); g.FillPath(b, b2); }
            g.ResetClip();
            using var pen2 = new Pen(_sel ? cur.Accent : _hover ? cur.SubText : cur.Border, _sel ? 2.5f : 1f);
            g.DrawPath(pen2, path);
        }
        TextRenderer.DrawText(g, Text + (_sel ? "  ✓" : ""), Pal.Bold, new Rectangle(2, 126, Width - 4, 22), _sel ? cur.Accent : cur.Text, TextFormatFlags.Left);
        TextRenderer.DrawText(g, _desc, Pal.Small, new Rectangle(2, 150, Width - 4, 20), cur.SubText, TextFormatFlags.Left | TextFormatFlags.EndEllipsis);
    }
}
