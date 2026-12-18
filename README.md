<div align="center">

<img src="docs/images/icon.png" width="96" alt="ClaNotiNow">

# ClaNotiNow

**Claude Code 가 일을 마치면 폰으로 알림: 무엇을 어떻게 끝냈는지, 남은 질문 · 후속 작업, 사용량까지**
*Get a phone notification when Claude Code finishes: what it did, how, what it is asking, and your usage limits*

![Windows](https://img.shields.io/badge/Windows-10%20%7C%2011-0078D4?logo=windows&logoColor=white)
![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![.NET](https://img.shields.io/badge/.NET-10-512BD4?logo=dotnet&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Compose-7F52FF?logo=kotlin&logoColor=white)
![License](https://img.shields.io/badge/license-MIT-green)
![Made with Claude](https://img.shields.io/badge/made%20with-Claude%20Code-D97757)
![Version](https://img.shields.io/badge/version-1.5.0-orange)

**[🌐 웹사이트](https://kgy9948.github.io/ClaNotiNow/)** · **[⬇ 다운로드](https://github.com/kgy9948/ClaNotiNow/releases/latest)**

[기능](#-기능) · [작동 방식](#-작동-방식) · [설치](#-설치) · [DeckNow 플러그인](#-decknow-플러그인) · [보안](#-보안과-개인정보) · [직접 빌드](#%EF%B8%8F-직접-빌드) · [English](#-english)

<img src="docs/images/phone_notif.png" width="70%" alt="폰 알림">

</div>

> [!NOTE]
> **AI로 만든 프로젝트입니다.** 이 앱의 코드 · 문서 · 웹사이트는 Anthropic의 AI 모델 **Claude(Claude Code)**를 사용해 만들었고, 작성자가 방향을 정하고 직접 써 보며 다듬었습니다.
> ClaNotiNow 는 Anthropic 의 공식 앱이 아닙니다. Claude Code 가 제공하는 후크(hooks)와 statusline 기능을 이용하는 개인 도구입니다.
> *Built with AI (Claude Code). Not an official Anthropic product; it uses Claude Code's documented hooks and statusline.*

PC 에는 **ClaNotiNow.exe**, 폰에는 **ClaNotiNow 앱**을 설치하고 QR 을 한 번 찍으면 됩니다.
이미 [DeckNow](https://github.com/kgy9948/DeckNow) 를 쓰고 있다면 앱 설정 → 실험실의 **Claude Code 알림 (ClaNotiNow)** 으로도 받을 수 있습니다.

---

## ✨ 기능

| | |
|---|---|
| ✅ **작업 완료** | Claude 가 일을 마치면 **무엇을 했는지**(마무리 요약)와 **어떻게**(걸린 시간 · 수정한 파일 · 실행한 명령)를 알림으로. 눌러 보면 마지막 답변 전문 |
| 🧩 **모든 세션이 끝났을 때** | 여러 세션을 동시에 돌리면 **마지막 세션이 끝날 때 한 번**, 세션별 요약을 묶어서 (설정에서 '세션마다'로 바꿀 수 있음) |
| ❓ **답이 필요할 때** | Claude 가 질문하거나(선택지 포함) 계획 승인을 기다리면 **다른 세션이 돌고 있어도 바로** |
| ⏳ **권한 확인 대기** | 명령 실행 허락을 기다리고 있을 때 |
| ➕ **후속 작업** | Claude 가 제안한 후속 작업 · 남은 질문을 함께 표시 |
| 🟠🔴 **사용량 경고** | 5시간 · 주간 사용량이 **80%(주황) · 90%(빨강) · 99% · 100%** 를 넘을 때 한 번씩 |
| 📊 **사용량 보기** | PC 창 · 옆 메뉴와 폰 앱에서 지금 5시간 · 주간 사용량과 초기화까지 남은 시간 (터미널 Claude Code 의 statusline 으로 받음) |
| 🔄🎉 **초기화 알림** | **5시간 한도 초기화**, **주간 한도 완전 초기화** 시각에 폰이 직접 알림 (PC 가 꺼져 있어도) |
| 🔒 **종단간 암호화** | 알림은 PC 에서 AES-256-GCM 으로 암호화되어 중계 서버를 거쳐 폰에서만 풀립니다 |
| ⬆️ **업데이트 확인** | PC 창과 폰 앱이 하루 한 번 GitHub 최신 릴리스를 확인하고, 새 버전이면 **받아서 설치**까지 한 번에 |
| 🧳 **실행 방식 선택** | **설치형**(시작 메뉴 · '설정 › 앱'에서 제거) · **포터블**(exe 폴더에 설정) · **DeckNow 플러그인** 중에서 고르고, 언제든 바꿀 수 있음 (폰은 다시 연결하지 않아도 됨) |
| 🌗 **Now 앱과 같은 모양** | ReNow · DeckNow 와 같은 심플 라이트 · 심플 다크 (왼쪽 메뉴 · 카드 · 토글). 시스템 테마 따라가기 또는 고정, PC 와 폰 모두 |
| 🪶 **가벼움** | PC 쪽은 상주 프로그램 없음 (Claude Code 가 부를 때만 0.5초 실행). 폰은 연결 하나만 유지 |
| 🐞 **버그 리포트 · 문의 · 후원** | PC 설정 창에서 개인정보를 가린 로그 ZIP 과 요약 메일을 만들고, 이메일 · X · 후원으로 바로 갑니다 |
| 🌙 **방해 금지 시간** | 폰 앱에서 시간대를 정하면 그 사이 알림은 소리 · 진동 없이 받아 목록에만 남김 (질문 · 권한 확인은 그대로 울리게 할 수 있음) |
| 🔎 **알림 기록 거르기 · 검색** | 완료 · 질문 · 사용량 · 초기화로 거르고 글자로 찾기. 펼친 알림은 복사 · 공유 · 하나만 지우기 |
| 🌐 **폰 앱 영어** | 폰 앱 화면이 기기 언어를 따라 한국어 · 영어로 (PC 가 보낸 요약 내용은 그대로) |
| ✨ **처음 설정** | PC 와 폰 모두 처음 켤 때 6단계 안내: 테마 · 언어 · 실행 방식 · 알림 권한 · 알림 규칙 · 방해 금지 시간 · 폰 연결 · 실험실. 모두 건너뛰기 가능, 설정에서 '처음 설정 다시' |
| 🧪 **실험실** | 폰 설정 맨 아래: 알림 소리 내어 읽기 · 대기 표시에 사용량 · 답 안 한 질문 다시 알리기 · 오래된 알림 자동 지우기 · 잠금 화면에서 내용 숨기기 · 답한 질문 알림 치우기, ⚙ 시스템 튜닝: 질문은 방해 금지 모드도 뚫기 · 모바일 데이터 항상 켜 두기 (모두 기본 꺼짐, ⚙ 은 켤 때 경고 · 원래 값 백업, '모두 되돌리기') |

<table><tr>
<td><img src="docs/images/phone_app.png" width="300" alt="폰 앱"></td>
<td><img src="docs/images/pc_window.png" width="520" alt="PC 설정 창"></td>
</tr></table>

## 🔧 작동 방식

```
Claude Code ── 후크(Stop · UserPromptSubmit · Notification · SessionEnd · PreToolUse) ──▶ ClaNotiNow.exe hook
            └─ statusline (rate_limits: 5시간 · 주간 사용량) ─────────────────────────▶ ClaNotiNow.exe statusline
                                                                                           │ transcript 를 읽어 요약
                                                                                           │ JSON → 압축 → AES-256-GCM
                                                                                           ▼
                                                     ntfy 중계 서버의 비밀 토픽 (암호문만 보관)
                                                                                           ▼
                                              폰의 ClaNotiNow 앱 (연결 하나 유지 → 풀어서 알림)
```

- **무엇을 했는지**: 세션 transcript 의 마지막 턴에서 마무리 요약(Claude 데스크톱 앱의 wrap-up recap)이나 마지막 답변 첫 문단을 씁니다.
- **어떻게**: 이번 턴에서 고친 파일(Edit · Write), 실행한 명령(Bash · PowerShell) 수, 걸린 시간.
- **질문**: AskUserQuestion · 계획 승인(ExitPlanMode)은 PreToolUse 후크로 그 순간에, 턴 끝의 질문은 Stop 후크로.
- **모든 세션 끝**: UserPromptSubmit 에서 '진행 중' 표시, Stop 에서 지우고, 다른 세션이 아직 진행 중이면 모아 두었다가 마지막에 한 번.
- **사용량**: Claude Code 는 사용량(5시간 · 주간 %, 초기화 시각)을 후크에는 주지 않고 **statusline 명령의 입력**에만 넣습니다. 그래서 ClaNotiNow 가 statusline 도 맡아 `🔔 5시간 75% · 주간 77%` 를 표시하면서 기록합니다. 이미 다른 statusline 을 쓰고 있으면 덮어쓰지 않고 사용량 알림만 꺼집니다.

## 📥 설치

1. [릴리스](https://github.com/kgy9948/ClaNotiNow/releases/latest)에서 `ClaNotiNow.exe`(PC)와 `ClaNotiNow-<버전>.apk`(폰)를 받습니다.
2. 폰에 APK 를 설치하고 엽니다. 알림 권한을 허용합니다.
3. PC 에서 `ClaNotiNow.exe` 를 열면 **실행 방식**을 고릅니다. 고른 방식대로 `~/.claude/settings.json` 에 후크가 더해집니다 (기존 설정은 그대로, 바꾸기 전 백업).
   - **설치형 (권장)**: `%LOCALAPPDATA%\Programs\ClaNotiNow` 로 복사, 시작 메뉴 바로가기, '설정 › 앱'에서 제거.
   - **포터블**: exe 가 있는 폴더에 `config.json` · 기록을 둡니다 (exe 옆에 `config.json` 이 있으면 포터블). exe 를 옮기면 **후크 설치**를 다시 누르세요.
   - **DeckNow 플러그인**: 이 PC 의 DeckNow 가 알림을 보냅니다 (아래 참고).
   - 나중에 창의 **실행 방식 바꾸기**로 바꿀 수 있고, 폰 연결은 그대로 유지됩니다.
4. 폰 앱에서 **QR 찍기**로 PC 창의 QR 을 찍습니다 (또는 PC 의 '코드 복사' → 폰의 '코드 붙여넣기').
5. PC 창의 **테스트 알림 보내기**로 확인. 새로 시작하는 Claude Code 세션부터 알림이 옵니다.

> 알림이 늦게 오면 폰 앱 설정의 **배터리 최적화 제외**를 눌러 주세요.
> 지우려면 설치형은 '설정 › 앱 › ClaNotiNow › 제거', 포터블은 PC 창의 **후크 제거** 후 폴더 삭제. 폰 앱은 폰에서 삭제.

## 🎛️ DeckNow 플러그인

[DeckNow](https://github.com/kgy9948/DeckNow) 앱의 **설정 → 실험실 → Claude Code 알림 (ClaNotiNow)** 을 켜면, PC 의 DeckNow 가 같은 판단 코드로 알림을 모아 태블릿 · 폰으로 보냅니다.

- 후크 설치도 앱에서 (**PC 에 후크 설치**). 후크는 `curl` 로 PC 의 DeckNow(127.0.0.1 만 받음)에 이벤트를 넘깁니다.
- 사용량 초기화는 늘 켜져 있는 DeckNow 가 PC 쪽에서 알립니다.
- DeckNow 앱이 살아 있는 동안 받습니다. 앱이 꺼져 있어도 받으려면 독립 ClaNotiNow 앱을 쓰세요. 둘을 함께 써도 됩니다.

## 🔒 보안과 개인정보

- 알림 내용(세션 제목 · 요약 · 질문 · 파일 이름)은 **PC 에서 암호화**되고, 키는 PC 와 QR 을 찍은 폰에만 있습니다. 중계 서버(기본 [ntfy.sh](https://ntfy.sh))는 무작위 토픽 이름과 암호문만 봅니다.
- 중계 서버는 PC 창에서 바꿀 수 있습니다 (직접 운영하는 ntfy 서버 등).
- **요약 · 질문 내용을 알림에 넣기**를 끄면 제목만 보냅니다.
- 계정 정보 · 토큰은 읽지 않습니다. 사용량은 Claude Code 가 statusline 에 넘겨주는 값만 씁니다.
- QR 이 다른 사람에게 보였다면 **새 키 만들기**로 바꾸세요.

## 🛠️ 직접 빌드

```powershell
# PC (.NET 10 SDK)
dotnet publish pc\ClaNotiNow.csproj -c Release -o dist
# 폰 (JDK 17+ · Android SDK 35)
cd android; .\gradlew.bat assembleRelease
```

서명 키(`android/signing/keystore.properties` + `release.jks`)가 없으면 debug 키로 서명합니다.
아이콘: NAMU.LABS 통합 아이콘 생성기 [`kgy9948.github.io/branding/namu_icons.py`](https://github.com/kgy9948/kgy9948.github.io/tree/main/branding).

| 폴더 | 내용 |
|---|---|
| `pc/src/Core.cs` | 후크 입력 · transcript 요약 · 세션 추적 · 사용량 판단 (DeckNow 플러그인과 같은 파일) |
| `pc/src/Relay.cs` | 압축 · AES-256-GCM · 중계 서버 전송 |
| `pc/src/SetupForm.cs` | 처음 설정 마법사 (6단계, 한국어 · 영어) |
| `pc/src/RunMode.cs` | 실행 방식 (설치형 · 포터블 · DeckNow 플러그인) 전환 · 제거 |
| `pc/src/Updater.cs` | GitHub 최신 릴리스 확인 · 새 실행 파일 받기 (교체는 `apply-update`) |
| `pc/src/HookSetup.cs` | `~/.claude/settings.json` 후크 · statusline 설치/제거 (백업) |
| `android/` | 폰 앱 (Compose, 연결 유지 서비스, 초기화 알람) |

---

## 🌐 English

**ClaNotiNow** sends a notification to your Android phone when Claude Code finishes working.

- **What and how**: the wrap-up summary (or the first paragraph of the last answer), time taken, files edited and commands run.
- **All sessions done**: with several sessions running, one combined notification when the last one finishes (or one per session).
- **Questions right away**: AskUserQuestion, plan approval and permission prompts, plus suggested follow-up tasks.
- **Usage**: alerts at 80% (orange), 90% (red), 99% and 100% of the 5-hour and weekly limits, and when each limit resets (the phone schedules these itself, so they arrive even if the PC is off).
- **End-to-end encrypted**: AES-256-GCM on the PC, relayed through a secret ntfy topic, decrypted only on the phone.
- **Install, portable or DeckNow plugin**: pick how the PC side runs and switch any time without re-pairing the phone.
- **Same look as the other Now apps**: the simple light and simple dark themes of ReNow and DeckNow (sidebar, cards, toggle switches), following the system theme or pinned, on the PC and the phone.
- **Update check**: both the PC window and the phone app check the latest GitHub release once a day and can download and install it.
- **Phone app (1.3.0)**: English UI (follows the device language), quiet hours (alerts arrive silently and stay in the list; questions can still ring), filter and search the alert list, copy · share · delete a single alert, bug report · email · X · support buttons.
- **First-run setup (1.5.0)**: a skippable 6-step guide on both the PC and the phone (theme, language, run mode, notification permission, alert rules, quiet hours, pairing, labs); reopen it from Settings.
- **Labs** (phone, all off by default): read alerts aloud, usage in the waiting notification, remind unanswered questions every 5 minutes (up to 3 times), auto-delete alerts older than 7 days, hide content on the lock screen, clear answered question alerts; ⚙ system tuning: questions break through Do Not Disturb, keep mobile data always on (warning on enable, original value backed up, *Revert all* button).
- **DeckNow plugin**: also available in DeckNow → Settings → Labs → *Claude Code alerts (ClaNotiNow)*.

Install: download `ClaNotiNow.exe` and the APK from [Releases](https://github.com/kgy9948/ClaNotiNow/releases/latest), click **Install hooks** on the PC, scan the QR with the phone app, then **Send test notification**.

Not affiliated with Anthropic. MIT licensed.
