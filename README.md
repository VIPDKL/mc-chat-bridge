# MC Chat Bridge

An Android, on-device chat reader for Minecraft Bedrock / NetEase mobile. It captures the game screen with MediaProjection, runs offline Chinese OCR, reconstructs chat lines, stores them locally, and exposes a small local HTTP/JSON API. No root required.

> Not affiliated with Mojang, Microsoft, or NetEase. Use only on devices and accounts you own.

**中文文档：** [使用说明](docs/使用说明.md) · [API 接口说明](docs/API接口说明.md)

**下载：** [v1.2.0 Release](https://github.com/VIPDKL/mc-chat-bridge/releases/tag/v1.2.0) — 已签名 APK 与 `SHA256SUMS.txt`。仓库只保留源码，不提交构建产物和签名 keystore。

## Why

Minecraft mobile chat is drawn as pixels, not as accessible text. Existing tools usually need root, a PC-side capture card, or manual screenshots. This project keeps everything on the phone:

- MediaProjection screen capture (primary path)
- Bundled offline ML Kit Chinese OCR
- Accessibility service as a fallback
- Local HTTP server, so a PC or another device on the same LAN can read chat as JSON
- No cloud upload, no PHP/MySQL runtime

`api.php` and `admin.php` are only **route names** served by the built-in Android HTTP server. There is no PHP interpreter on the phone.

## Features

- **Chat-only crop** — default region `0.02,0.11,0.50,0.89`, excluding the top title bar, the bottom input bar, and the right-side “friends chat” button.
- **Line reconstruction** — ML Kit often merges multiple visual lines into one `Text.Line`. The parser reclusters `Text.Element`s by vertical center and restores visual lines.
- **Short-message protection** — a line only continues onto the next line when the previous line actually reaches the content right edge. Short system messages such as “你已被给予 530 个胡萝卜” stay separate.
- **Color / shadow enhancement** — upscale, max-RGB grayscale, and contrast stretch before OCR. This helps white, red, blue, green, and shadowed Minecraft fonts.
- **Persistent history** — up to 1000 messages in `files/chat_history.json`; export CSV / JSON / TXT, full backup, overwrite import, delete one, clear all.
- **Player name and keywords** — default local player name `1257奥利给`; mark `self`, auto-add the name as a detection keyword, support include/block keyword lists.
- **Custom crop** — drag a box on a live screenshot in the web admin; “apply crop” writes normalized ratios.
- **Rootless keep-alive** — capture foreground service, independent guard foreground service, JobScheduler, 15-minute Alarm, boot receiver, battery-optimization exemption, screen-on wake lock, optional overlay, Shizuku enhancement.
- **Local admin** — status, permissions, chat history, logs, file browser, downloads, config, API key, password change.

## Requirements

- Android 10+ (API 29), target API 36
- A device that can grant MediaProjection; screen capture permission must be re-granted after reboot or force-stop
- Same Wi-Fi / hotspot for PC access
- JDK 17 and Android SDK 36 to build

## Build

The repository does **not** contain a signing keystore or passwords. Build a debug APK with Android Studio, or build a signed release by supplying environment variables:

```bash
cd mc-chat-bridge

export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/Android/Sdk
export ANDROID_SDK_ROOT=$ANDROID_HOME

export MCBRIDGE_KEYSTORE=/absolute/path/to/your.jks
export MCBRIDGE_STOREPASS='your-store-password'
export MCBRIDGE_KEY_ALIAS='your-key-alias'
export MCBRIDGE_KEYPASS='your-key-password'

gradle :app:assembleRelease
```

If `MCBRIDGE_KEYSTORE` is absent or the passwords are empty, the release build is left unsigned instead of failing. The Gradle wrapper is not committed; use Gradle 8.14.x or open the project in Android Studio.

Run unit tests:

```bash
gradle :app:testDebugUnitTest
```

The tests use Robolectric. Some local builds need `robolectric.offline` / `robolectric.dependency.dir`; adjust `app/build.gradle` or use a normal network-enabled Gradle cache.

## Quick start

1. Install the APK.
2. Grant notifications, MediaProjection, battery-optimization exemption, and optionally overlay / all-files / accessibility / Shizuku.
3. Open Minecraft, expand the chat panel.
4. In the app, tap **Start listening** and allow **entire screen** capture.
5. Open the admin page from a PC on the same LAN:

```text
http://PHONE_IP:6486/admin.php
```

6. Use the live screenshot to confirm the red crop box only covers chat text.
7. Read chat through the API:

```text
http://PHONE_IP:6486/api.php?limit=20
```

With API key enabled:

```bash
curl -H "X-API-Key: YOUR_KEY" \
  "http://PHONE_IP:6486/api.php?type=chat&limit=50"
```

## API at a glance

`GET /api.php` supports `limit`, `since_id`, `since_time`, `q`, `sender`, `type`, `self`, `keyword`, `blocked`, `order`, `format`, `fields`, `wrap`, `pretty`, and `system`. See [API 接口说明](docs/API接口说明.md) for the full contract.

Minimal polling loop:

```python
import time, requests

BASE = "http://192.168.1.50:6486/api.php"
last_id = 0
while True:
    r = requests.get(BASE, params={"since_id": last_id, "limit": 200}, timeout=5)
    for m in r.json()["messages"]:
        print(m["id"], m.get("sender"), m["text"])
        last_id = max(last_id, m["id"])
    time.sleep(1.5)
```

## Architecture

```text
MediaProjection -> Bitmap crop -> OCR enhance -> ML Kit Chinese OCR
                                                   |
                                          element line reconstruction
                                                   |
                                            ChatParser / ChatFilter
                                                   |
                                      ChatStore (1000 msgs, JSON file)
                                                   |
                              HttpServer (/api.php, /admin.php, /download)
```

Fallback: `ChatAccessibilityService` reads node text from `com.mojang.minecraftpe` / `com.netease.mc` when screen capture is unavailable.

Key source files:

- `Config.java` — defaults, crop ratios, flags
- `OcrEngine.java` — enhancement and element clustering
- `ChatParser.java` — UI filtering, line grouping, message extraction
- `ChatFilter.java` — self name, keywords, blocking
- `ChatStore.java` — persistence, backup, import
- `HttpServer.java` / `AdminPage.java` — local API and web UI
- `GuardService.java` / `KeepAliveJobService.java` — rootless keep-alive

## Permissions and privacy

- Screen capture, notifications, foreground services, wake lock, boot receiver, overlay, optional all-files access, optional accessibility, optional Shizuku.
- OCR and chat history stay on the device. No analytics, no cloud upload.
- The HTTP server binds to the LAN. Do not expose port `6486` to the public Internet.
- Chat logs can contain other players’ names and messages. Back up and share responsibly.

## Known limitations

- No root means no absolute protection from OEM task killers. Battery settings and autostart whitelists are still required.
- MediaProjection consent cannot survive a reboot or force-stop.
- Offline OCR is best-effort. Artistic fonts, very low contrast, heavy outlines, and overlapping chat panels can still fail.
- Android 10+ scoped storage limits file browsing; `Android/data` and `Android/obb` are not fully readable without root.
- Shizuku is shell-level, not root.
- The included tests cover parsing, persistence, HTTP, and admin rendering; real-device OCR quality depends on the game UI and resource pack.

## License

MIT. See [LICENSE](LICENSE).
