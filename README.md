<div align="center">

# ⏰ Alarmax

**A tiny, fully-local Android alarm clock.**

As many alarms as you need — no settings spiral, no accounts, no internet,
no ads, no subscriptions.

![Android](https://img.shields.io/badge/Android-API_26%2B-3DDC84?logo=android&logoColor=white)
![Java](https://img.shields.io/badge/Java-17-ED8B00?logo=openjdk&logoColor=white)
![Release APK](https://img.shields.io/badge/Release_APK-%7E45_KB-blue)
![Dependencies](https://img.shields.io/badge/Dependencies-none-brightgreen)
![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)
[![Build APK](https://github.com/bberkay/alarmax/actions/workflows/build.yml/badge.svg)](https://github.com/bberkay/alarmax/actions/workflows/build.yml)

</div>

---

## ✨ Features

- **Any number of alarms** — tap **+**, spin the wheels to a time, **Save**.
  Tap a card to change or delete it; flip its switch to turn it on or off.
- **Repeat on the days you pick** — no days picked means it rings once and
  switches itself off; pick some and it rings every week on those days.
- The top of the list always shows **how long until the next alarm rings**.
- **Pick the sound** — choose the built-in loud beep or one of your phone's
  own alarm sounds (tapping one plays a preview). All alarms share the choice.
- **Follows your system settings** — light/dark theme, 12/24-hour clock,
  language, and first day of the week.
- **Full-screen ringing** over the lock screen, with a big **Dismiss** button.
- **Reschedules automatically** after reboot, time changes, and app updates.

## 🔔 How ringing works

- Schedules with `AlarmManager.setAlarmClock(...)` — the strongest exact-alarm
  API that is exempt from Doze. Falls back to `setAndAllowWhileIdle` if
  exact-alarm permission isn't granted.
- At ring time it acquires a wakelock, starts a **media-playback foreground
  service**, raises the **alarm stream volume to max** (your previous volume
  is saved and restored afterwards), grabs **audio focus**, falls back to
  **raising the media stream** if the alarm stream can't be raised, **loops
  the chosen sound**, and vibrates.
- If that sound can't be opened or breaks off, the **built-in synthesized
  beep takes over**, so you're never left in silence.
- **Dual output (best effort):** one player per output device with
  `setPreferredDevice`, so the **speaker and connected earbuds/headset can
  play at once**. Android normally routes to a single output, so whether both
  physically sound depends on your phone's audio hardware.

## ⚡ Built to stay fast

- **No libraries at all** — not even AndroidX. Only framework widgets, so the
  release APK is about **45 KB**.
- **One system alarm, however many alarms you have.** Only the soonest alarm
  is registered with `AlarmManager`; when it rings, the next one is registered.
- **Launch does the minimum.** The time wheels and permission card are built
  the first time they're shown, not at startup, and the window paints its own
  background so nothing is drawn twice.
- **Alarms are one short string** in `SharedPreferences`, parsed once per
  process — no database to open before an alarm can ring.
- The list recycles its cards and redraws once a minute, and only while it's
  on screen. Your phone's sounds are looked up on a background thread, and
  only when you open the list.

## 🔒 Privacy

Alarmax is **100% on-device**: no accounts, no tracking, no analytics, and
**no network code at all** — the app doesn't even request the `INTERNET`
permission. Alarms are stored locally on your phone and nowhere else.

## ⚠️ Honest limits

> [!WARNING]
> No app can *guarantee* ringing on every device: **hardware mute, a broken
> speaker, dead battery, force-stop, or aggressive vendor battery killers**
> can still stop it. On some phones (Xiaomi, Oppo, etc.) allow autostart /
> disable battery optimization for reliability, and note that Do Not Disturb
> can silence alarms if you disallow them.

- "Speaker + earbuds simultaneously" is best-effort; many devices route to
  one output. For a system sound it also needs Android 9 or later — on
  Android 8 only the built-in beep is sent to both outputs.
- Alarms that fall in the same minute ring once, and an alarm that comes due
  while another is still ringing joins it rather than starting over.

## 🛠️ Build

### Requirements

|                         |                              |
| ----------------------- | ---------------------------- |
| JDK                     | 17 or newer                  |
| Android SDK             | compileSdk / targetSdk 35    |
| Minimum Android version | API 26 (Android 8.0)         |
| Gradle (via wrapper)    | 9.5.0                        |
| Android Gradle Plugin   | 9.3.1                        |

Set `sdk.dir` in `local.properties` to your Android SDK location
(this file is machine-specific and covered by `.gitignore`).

> [!NOTE]
> If your default JDK isn't suitable for this project, pin one in your
> **user-level** `~/.gradle/gradle.properties` (`org.gradle.java.home=...`).
> Never commit a machine-specific `org.gradle.java.home` path to the repo's
> `gradle.properties` — it breaks every other machine and CI.

### Clone and build

```sh
git clone https://github.com/bberkay/alarmax.git
cd alarmax

./gradlew assembleDebug     # -> app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease   # -> app/build/outputs/apk/release/app-release[-unsigned].apk
```

Install the debug build with:

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### Signing the release

The release build is shrunk with R8. Without a signing key it comes out
**unsigned** — sign it before installing or distributing it.

Create `key.properties` at the repo root (git-ignored — never commit it or
your keystore) and point it at your key:

```properties
storeFile=../release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

For CI-signed releases, add these repository secrets instead; the workflow
decodes the keystore and writes `key.properties` for the build:

| Secret                      | Value                     |
| --------------------------- | ------------------------- |
| `ANDROID_KEYSTORE_BASE64`   | `base64 -w 0 release.jks` |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore password         |
| `ANDROID_KEY_ALIAS`         | Key alias                 |
| `ANDROID_KEY_PASSWORD`      | Key password              |

Without the secrets, CI still builds successfully, but the release APK is
uploaded unsigned and the release notes warn about it.

### Continuous integration

The **Build APK** workflow (`.github/workflows/build.yml`) runs on every push
to `main`, every pull request, and manually via **Run workflow**. It builds
the debug and release APKs and uploads both as workflow artifacts (Actions
tab → the run → Artifacts). Pushing a version tag such as `v1.0.0` also
publishes a GitHub Release with the release APK attached.

## 🧩 Tech stack

|            |                                         |
| ---------- | --------------------------------------- |
| Language   | Java 17                                 |
| Platform   | Android (framework APIs only)           |
| Dependencies | **None** — no AndroidX, no third-party libraries |
| Networking | None — fully offline                    |
| Storage    | `SharedPreferences` (local only)        |

<details>
<summary>📁 Source layout</summary>

```
app/src/main/java/io/github/bberkay/alarm/
├── MainActivity.java       # Alarm list
├── AlarmEditor.java        # Add / edit alarm sheet
├── AlarmRingActivity.java  # Full-screen ringing screen
├── AlarmService.java       # Foreground service that plays the sound
├── AlarmScheduler.java     # Registers the next alarm with AlarmManager
├── AlarmReceiver.java      # Fires when an alarm is due
├── BootReceiver.java       # Reschedules after reboot / time changes
├── AlarmStore.java         # Local storage for alarms
├── SoundPicker.java        # Built-in beep + system alarm sounds
├── DualOutputPlayer.java   # Speaker + headset playback (best effort)
├── ToneSynth.java          # Synthesized fallback beep
├── Alarm.java              # Alarm model
└── Format.java             # Time formatting helpers
```

</details>

## 📄 License

Released under the [MIT License](LICENSE).
