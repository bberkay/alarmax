# Alarmax

A tiny, fully-local Android alarm clock. As many alarms as you need, no settings spiral,
no accounts, no internet, no ads, no subscriptions.

## What it does
- **Any number of alarms.** Tap **+**, spin the wheels to a time, **Save**. Tap a card to
  change or delete it; flip its switch to turn it on or off.
- **Repeat on the days you pick.** No days picked means it rings once and switches itself
  off; pick some and it rings every week on those days.
- The top of the list always says **how long until the next alarm rings**.
- **Pick the sound.** The button beside the name opens a list of the built-in loud beep
  and the phone's own alarm sounds; tapping one plays it. All alarms share the choice.
- Follows the system light/dark theme, 12/24-hour clock, language and first day of the week.
- Schedules with `AlarmManager.setAlarmClock(...)` — the strongest exact-alarm API,
  exempt from Doze; falls back to `setAndAllowWhileIdle` if exact-alarm permission
  isn't granted; reschedules automatically after reboot / time changes.
- At ring time: acquires a wakelock, starts a **media-playback foreground service**,
  raises **alarm stream volume to max** (saves & restores your previous volume),
  grabs **audio focus**, falls back to **raising the media stream** if the alarm
  stream can't be raised, **loops the chosen sound**, and vibrates. If that sound
  can't be opened or breaks off, the built-in synthesized beep takes over.
- **Dual output (best effort):** one player per output device with
  `setPreferredDevice`, so the **speaker AND connected earbuds/headset can play at
  once**. Android normally routes to a single output; whether both physically sound
  depends on your phone's audio hardware — stock Android cannot guarantee it.
- Full-screen ringing screen over the lock screen (`USE_FULL_SCREEN_INTENT`,
  `setShowWhenLocked`, `setTurnScreenOn`); big **Dismiss** button.

## Built to stay fast
- **No libraries at all**, not even AndroidX: only framework widgets. The release APK is
  about 45 KB.
- **One system alarm, however many alarms you have.** Only the soonest one is registered
  with `AlarmManager`; when it rings, the next one is registered.
- **Launch does the minimum.** The time wheels and the permission card are built the first
  time they are shown, not at startup; the switches are plain shapes instead of the stock
  animated ones; and the window paints its own background so nothing is drawn twice.
- **Alarms are one short string** in `SharedPreferences`, parsed once per process — no
  database to open before the alarm can ring.
- The list recycles its cards and redraws once a minute, and only while it is on screen.
- The phone's sounds are looked up on a background thread, and only when you open the list.

## Honest limits
- No app can *guarantee* ringing on every device: **hardware mute, a broken speaker,
  dead battery, force-stop, or aggressive vendor battery killers** can still stop it.
  On some phones (Xiaomi/Oppo/etc.) you must allow autostart / disable battery
  optimization for reliability. DND can silence things if you disallow alarms.
- "Speaker + earbuds simultaneously" is best-effort; many devices route to one output.
  For a system sound it also needs Android 9 or later; on Android 8 only the built-in
  beep is sent to both.
- Alarms that fall in the same minute ring once, and an alarm that comes due while
  another is still ringing joins it rather than starting over.

## Build
Requires JDK 17+ and the Android SDK (`sdk.dir` in `local.properties`). The wrapper
fetches Gradle 9.5.0; the project uses Android Gradle Plugin 9.3.1, compileSdk 35, minSdk 26.

```sh
./gradlew assembleDebug        # -> app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease      # -> app/build/outputs/apk/release/app-release[-unsigned].apk
```
Install: `adb install -r app/build/outputs/apk/debug/app-debug.apk`

The release build is shrunk with R8. Without a signing key it comes out
unsigned (`app-release-unsigned.apk`); sign it before installing.

### Continuous integration

The **Build APK** workflow (`.github/workflows/build.yml`) runs on every push
to `main`, every pull request, and manually via **Run workflow**. It builds the
debug and release APKs, uploads both as workflow artifacts (Actions tab -> the
run -> Artifacts), and pushing a version tag such as `v1.0.0` also publishes a
GitHub Release with the release APK attached.

### Signing the release

Create `key.properties` at the repo root (git-ignored - never commit it or your
keystore) and point it at your key:

```properties
storeFile=../release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

For CI-signed releases, add these repository secrets instead; the workflow
decodes the keystore and writes `key.properties` for the build:

| Secret                      | Value                      |
| --------------------------- | -------------------------- |
| `ANDROID_KEYSTORE_BASE64`   | `base64 -w 0 release.jks`  |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore password          |
| `ANDROID_KEY_ALIAS`         | Key alias                  |
| `ANDROID_KEY_PASSWORD`      | Key password               |

Without the secrets, CI still builds successfully, but the release APK is
uploaded unsigned and the release notes warn about it.

No third-party libraries. 100% on-device; the app has no network code.
