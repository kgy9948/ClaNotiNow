# 변경 기록 · Changelog

## 1.9.1 (2026-12-26) — Android 개발자 확인 안내 · Android developer verification notice
- **Android 1.9.1**: 앱을 켜면 Google 의 'Android 개발자 확인' 제도를 알려 주는 안내가 나옵니다. 이번만 닫기 · 다음 업데이트까지 닫기 · 평생 보지 않기 중에서 고르고, 설정에서 다시 볼 수 있습니다
- **PC**: 전원이 나가거나 다른 프로그램이 잡고 있어 설정 파일을 읽지 못해도 폰 연결과 설정을 잃지 않습니다. 설정을 나란히 하나 더 저장해 두었다가 거기서 되살립니다
- **PC**: 앱 안에서 받은 새 버전을 릴리스의 확인 값(SHA-256)과 견줍니다. 인터넷이 중간에 멈추면 30초 뒤에 알려 줍니다

---
- **Android 1.9.1**: A notice about Google's Android developer verification appears when the app opens. Close it once, until the next update or for good; Settings can bring it back
- **PC**: your phone pairing and settings survive a power cut or a settings file that another program is holding. A second copy is kept and used when the first cannot be read
- **PC**: new versions downloaded inside the app are checked against the release's SHA-256, and a stalled download tells you after 30 seconds

## 1.9.0 (2026-12-25) — 새 이름 PingMen · New name: PingMen
- **이름이 PingMen 으로 바뀌었습니다** (옛 이름 ClaNotiNow). 설정과 기록은 그대로 이어집니다. 연결한 폰은 QR 을 다시 찍지 않아도 되고, 옛 이름의 폰 앱에도 알림이 그대로 갑니다.
- **Claude Code 후크도 이어받습니다**: 걸려 있던 후크를 새 이름의 파일로 바꿉니다 (바꾸기 전에 settings.json 을 백업). 열어 둔 Claude Code 세션이 부르는 옛 파일은 새 버전으로 바꿔 7일 동안 남겨 두므로 알림이 끊기지 않습니다.
- **새 아이콘 · 시작 화면 · 색**: 아이콘과 시작 애니메이션을 새로 그리고, 버튼과 강조 색을 맞췄습니다 (Windows · Android).
- **업데이트한 뒤 다시 켜기**: 업데이트가 끝나면 앱을 다시 열지 고를 수 있습니다. Android 는 다시 여는 것이 막혀 있으면 알림으로 알려 줍니다.
- **명령줄**: `PingMen.exe status` 로 후크 상태를, `PingMen.exe test` 로 시험 알림을 확인합니다. `--json` 을 붙이면 다른 프로그램이 읽기 좋은 한 줄로 답합니다.

---
- **ClaNotiNow is now called PingMen.** Settings and history carry over. Your phone stays paired without scanning the QR again, and alerts also reach the phone app with the old name.
- **Claude Code hooks carry over**: existing hooks are switched to the file with the new name (settings.json is backed up first). The old file, which sessions already open still call, is replaced with the new version and kept for 7 days, so no alert is lost.
- **New icon, start animation and colours** on Windows and Android.
- **Reopen after updating**: choose whether the app opens again when an update is finished. Android shows a notification when reopening is blocked.
- **Command line**: `PingMen.exe status` shows the hook state and `PingMen.exe test` sends a test alert; add `--json` for a one-line answer that other programs can read.

## 1.8.0 (2026-12-24) — 모두 끝나면 내가 정한 말로 · Your own text when everything is done
- **모든 작업이 끝났을 때 정해 둔 글을 알림으로**: 진행 중인 세션이 하나도 없으면 정한 글이 알림 제목으로 뜹니다 (기본 "모든 작업이 끝났습니다."). 무엇을 했는지는 그 아래에 나옵니다. '알림 규칙' 페이지에서 켜고 끄거나 글을 바꾸고, 폰으로 보내 볼 수 있습니다
- 고침: Claude 가 뒤에서 에이전트를 돌리는 동안에도 '작업 완료' 알림이 오던 것. 이제 뒤의 작업까지 끝난 뒤에 알립니다
- 명령줄: `ClaNotiNow done [내용]` · `ClaNotiNow alldone on|off|text <글>`

---
- **Your own text when everything is done**: when no session is working any more, the text you chose is the alert's title (default "모든 작업이 끝났습니다."), with the summaries below it. Turn it on or off, change it and try it on the Alert rules page
- Fixed: "done" alerts arrived while Claude still had agents running in the background. The alert now waits for them
- Command line: `ClaNotiNow done [text]` · `ClaNotiNow alldone on|off|text <text>`

## 1.7.0 (2026-12-22) — 부팅 애니메이션 · Startup animation
- **앱을 켤 때 짧은 부팅 애니메이션**: 종이 흔들리고 알림 점이 켜집니다. 이어서 로고 자리에서 원이 열리며 바로 앱 화면이 나옵니다 (약 1.5초)
- **끄기**: 테마 의 부팅 애니메이션 항목. 클릭하거나 키를 누르면 그때만 건너뜁니다. Windows 의 애니메이션 효과를 꺼 두었으면 나오지 않습니다
- **Android 앱**에도 같은 애니메이션과 끄기 스위치 (설정). 화면을 누르면 건너뜁니다

---
- **A short startup animation**: the bell swings and its notification dot lights up, then a circle opens from the logo onto the app (about 1.5 s)
- **Turn it off** with the startup animation switch in Theme. Click or press a key to skip it once. It does not play when animation effects are off in Windows
- **The Android app** has the same animation and switch (in Settings). Tap the screen to skip it

## 1.6.0 (2026-12-22) — 앱 안에서 업데이트 · 깜빡임 고침 · In-app updates, flicker fixes
- **업데이트를 ClaNotiNow 안에서 끝냅니다**: 새 업데이트 창에서 달라진 점을 보고 '지금 업데이트' 를 누르면 받기 · 설치 · 다시 열기까지 합니다. 브라우저를 열지 않습니다. 연결한 폰과 후크 · 설정은 그대로 남습니다
- **페이지를 바꿀 때 깜빡이던 것 고침**: 예전에는 덜 그려진 화면이 최대 0.1초 동안 조각조각 보였습니다. 이제 다 그린 뒤 한 번에 바뀝니다

---
- **Updates finish inside ClaNotiNow**: the new update window shows what changed, then downloads, installs and reopens the app. No browser; your paired phone, hooks and settings are kept
- **No more flicker when switching pages**: half-drawn pages used to show for up to 0.1 s; the new page now appears all at once

## 1.5.0 (2026-12-18)

### 처음 설정 마법사 (PC · 폰)
- **폰 앱**: 처음 켜면 6단계 안내가 나옵니다. ① 모양 (테마 자동 · 심플 라이트 · 심플 다크, **화면 언어 자동 · 한국어 · English**) → ② 알림 받기 (알림 권한 · 배터리 최적화 제외 · 종류별 소리) → ③ 알림 옵션 (5시간 · 주간 초기화 알림, 방해 금지 시간, 업데이트 확인) → ④ PC 연결 (QR 찍기 · 코드 붙여넣기 · 테스트) → ⑤ 실험실 (기존 경고 창 그대로) → ⑥ 끝 (고른 것 요약).
- **PC 창**: 처음 켜면 나오던 '실행 방식' 고르기를 6단계 마법사로 바꿨습니다. ① 테마 → ② 실행 방식 (설치형 · 포터블 · DeckNow) → ③ 알림 규칙 → ④ 폰 연결 (QR · 코드 복사 · 중계 서버) → ⑤ 업데이트 · 실험실 안내 → ⑥ 끝 (요약 · 테스트 알림). Windows 표시 언어를 따라 한국어 · 영어로 나옵니다.
- 모든 단계는 **건너뛰기** 가능하고, 고르지 않으면 지금 기본값 그대로입니다. 실행 방식(설치 · 후크)은 '시작하기'를 눌렀을 때만 적용됩니다.
- 한 번 열리면 본 것으로 쳐서 다시 뜨지 않으며, 이미 쓰던 사람에게는 업데이트 뒤에도 뜨지 않습니다. 다시 보려면 폰은 **설정 › 도움 · 문의 › 처음 설정 다시**, PC 는 **정보 · 업데이트 › 처음 설정 다시**.
- 폰 앱 설정 › 테마에 **언어** (자동 · 한국어 · English) 추가. PC '알림 규칙'에 **사용량 경고** 켜기/끄기 추가.

---

### First-run setup (PC and phone)
- **Phone app**: a 6-step guide on first launch. ① Look (theme auto · Simple Light · Simple Dark, **language auto · Korean · English**) → ② Getting alerts (notification permission, battery optimization, per-type sound) → ③ Alert options (5-hour and weekly reset alerts, quiet hours, update check) → ④ Connect to your PC (scan QR · paste code · test) → ⑤ Labs (with the same warnings as before) → ⑥ All set (summary).
- **PC window**: the "how it runs" chooser shown on first launch is now a 6-step wizard. ① Theme → ② How it runs (installed · portable · DeckNow) → ③ Alert rules → ④ Connect your phone (QR · copy code · relay server) → ⑤ Updates and Labs → ⑥ All set (summary · test alert). It follows the Windows display language (Korean or English).
- Every step can be **skipped**, and nothing changes unless you choose it. The run mode (install and hooks) is applied only when you press Get started.
- It counts as seen once opened, and existing users do not get it after updating. Open it again from **Settings › Help · contact › Run first-time setup again** on the phone, or **About · Updates › Run setup again** on the PC.
- The phone app's Theme card has a **Language** choice (auto · Korean · English). The PC Alert rules page has a **Usage warnings** switch.

## 1.4.1 (2026-12-18)
- 업데이트 확인이 사이트의 releases.json 을 먼저 읽어 GitHub 요청 한도(403)에 덜 걸립니다.
- 폰 앱도 1.4.1 로 맞췄습니다 (코드는 그대로). 1.4.0 폰에 새 버전 안내가 되풀이되던 문제를 막습니다.
---
- Update checks read the site's releases.json first, so they hit GitHub's rate limit (403) less often.
- The phone app is 1.4.1 too (no code change), so 1.4.0 phones no longer get the same update notice again and again.

## 1.4.0 (2026-12-18)

### 실험실 2차 (폰 설정 맨 아래, 모두 기본 꺼짐)
- 🧪 **잠금 화면에서 내용 숨기기**: 폰이 잠겨 있을 때 온 알림은 '새 알림'으로만 보이고, 잠금을 풀면 내용이 나타납니다.
- 🧪 **답한 질문 알림 치우기**: 같은 세션에서 다음 알림이 오면 (Claude 가 다시 움직이면) 그 세션의 앞 질문 알림을 지우고 '다시 알리기'도 멈춥니다.
- 🧪 ⚙ **질문은 방해 금지 모드도 뚫기** (시스템): 방해 금지 접근 권한으로 '질문 (방해 금지 무시)' 채널(ask_dnd)을 만들어 질문 · 권한 확인 알림이 폰의 방해 금지 중에도 울립니다. 끄면 채널을 지우고, 원래 권한이 없었으면 권한 화면을 열어 줍니다.
- 🧪 ⚙ **모바일 데이터 항상 켜 두기** (시스템): Settings.Global `mobile_data_always_on` = 1 로 Wi-Fi 가 끊겨도 알림 연결이 바로 넘어갑니다. adb 로 WRITE_SECURE_SETTINGS 를 준 경우만 동작하고, 원래 값을 저장해 두었다가 끄면 정확히 되돌립니다.
- ⚙ 기능은 켤 때 무엇을 바꾸는지 · 생길 수 있는 문제 · 되돌리는 법을 보여 주고 '이해했고 켭니다'를 눌러야 켜집니다.
- **실험실 › 모두 되돌리기**: 실험 기능을 모두 끄고 바꾼 시스템 값 · 권한을 원래대로.

### PC
- 바뀐 기능 없음. 폰 앱과 같은 1.4.0 으로 맞췄습니다.

---

### Labs round 2 (bottom of phone settings, all off by default)
- 🧪 **Hide content on the lock screen**: alerts that arrive while the phone is locked show only "New alert"; the content appears when you unlock.
- 🧪 **Clear answered question alerts**: when the next alert from the same session arrives (Claude is moving again), its earlier question alert is removed and reminders stop.
- 🧪 ⚙ **Questions break through Do Not Disturb** (system): with Do Not Disturb access, a "Questions (ignore Do Not Disturb)" channel (ask_dnd) lets question and permission alerts ring during Do Not Disturb. Turning it off deletes the channel and, if the app did not have the permission before, opens the permission screen.
- 🧪 ⚙ **Keep mobile data always on** (system): sets Settings.Global `mobile_data_always_on` = 1 so alerts switch to mobile data right away when Wi-Fi drops. Works only if WRITE_SECURE_SETTINGS was granted with adb; the original value is saved and restored exactly when turned off.
- ⚙ labs show what changes, possible problems and how to undo, and turn on only after "I understand, turn on".
- **Labs › Revert all**: turns every lab off and restores the system values and permissions they changed.

### PC
- No feature changes; version aligned to 1.4.0 with the phone app.

## 1.3.0 (2026-12-18)

### 새 기능 (폰 앱)
- **영어 화면**: 폰 앱이 기기 언어를 따라 한국어 · 영어로 나옵니다. (PC 가 보낸 요약 내용은 그대로)
- **방해 금지 시간**: 정한 시간대에는 알림을 소리 · 진동 없이 받고 목록에만 남깁니다. 질문 · 권한 확인은 그대로 울리게 할 수 있습니다. '종류별 소리 · 진동' 바로가기도 추가.
- **알림 기록 거르기 · 검색**: 완료 · 질문 · 사용량 · 초기화로 거르고 글자로 찾습니다. 펼친 알림은 복사 · 공유 · 하나만 지우기. '모두 지우기'는 한 번 더 묻습니다.
- **도움 · 문의**: 버그 리포트(앱 · Android 버전과 연결 상태를 채운 메일, 키 · 토픽은 넣지 않음) · 이메일 · X · 후원 · 웹사이트 · GitHub.

### 실험실 (설정 맨 아래, 모두 기본 꺼짐)
- 🧪 알림 소리 내어 읽기 (TTS, 방해 금지 시간 · 무음 모드에서는 말하지 않음)
- 🧪 대기 표시에 사용량 (늘 떠 있는 대기 알림에 5시간 · 주간 %)
- 🧪 답 안 한 질문 다시 알리기 (앱을 열지 않으면 5분마다 최대 3번)
- 🧪 오래된 알림 자동 지우기 (7일 지난 기록, 켤 때 한 번 더 확인)

### PC
- 바뀐 기능 없음. 폰 앱과 같은 1.3.0 으로 맞췄습니다 (업데이트 확인이 같은 릴리스를 봄).

---

### New (phone app)
- **English UI**: the phone app follows the device language (Korean or English). Summaries sent by the PC are unchanged.
- **Quiet hours**: alerts in the chosen time range arrive without sound or vibration and stay in the list; questions and permission requests can still ring. Added a shortcut to per-type sound and vibration settings.
- **Filter and search the alert list**: by done · questions · usage · resets and by text. An expanded alert can be copied, shared or deleted on its own. "Clear all" now asks first.
- **Help · contact**: bug report (an email with the app and Android version and connection state, never keys or topics), email, X, support, website and GitHub.

### Labs (bottom of settings, all off by default)
- 🧪 Read alerts aloud (text-to-speech, silent in quiet hours and silent mode)
- 🧪 Usage in the waiting indicator (5-hour and weekly percent in the always-on notification)
- 🧪 Remind me of unanswered questions (every 5 minutes, up to 3 times, until you open the app)
- 🧪 Auto-delete old alerts (older than 7 days, asks once more when turned on)

### PC
- No feature changes; version aligned to 1.3.0 with the phone app (both check the same release).

Older versions: https://github.com/kgy9948/ClaNotiNow/releases
