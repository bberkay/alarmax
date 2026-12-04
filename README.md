# Simple Alarm

A tiny, fully-local Android alarm clock. One screen, one alarm, no settings spiral,
no accounts, no internet, no ads, no subscriptions.

## What it does
- Pick a time, flip **Alarm on**. That's it.
- **Repeat daily** optional.
- Schedules with `AlarmManager.setAlarmClock(...)` — the strongest exact-alarm API,
  exempt from Doze; falls back to `setAndAllowWhileIdle` if exact-alarm permission
  isn't granted; reschedules automatically after reboot / time changes.
- At ring time: acquires a wakelock, starts a **media-playback foreground service**,
  raises **alarm stream volume to max** (saves & restores your previous volume),
  grabs **audio focus**, falls back to **raising the media stream** if the alarm
  stream can't be raised, plays a **loud looping synthesized tone**, and vibrates.
- **Dual output (best effort):** one `AudioTrack` per output device with
  `setPreferredDevice`, so the **speaker AND connected earbuds/headset can play at
  once**. Android normally routes to a single output; whether both physically sound
  depends on your phone's audio hardware — stock Android cannot guarantee it.
- Full-screen ringing screen over the lock screen (`USE_FULL_SCREEN_INTENT`,
  `setShowWhenLocked`, `setTurnScreenOn`); big **Dismiss** button.

## Honest limits
- No app can *guarantee* ringing on every device: **hardware mute, a broken speaker,
  dead battery, force-stop, or aggressive vendor battery killers** can still stop it.
  On some phones (Xiaomi/Oppo/etc.) you must allow autostart / disable battery
  optimization for reliability. DND can silence things if you disallow alarms.
- "Speaker + earbuds simultaneously" is best-effort; many devices route to one output.

## Build
Requires JDK 17+, Android SDK, Gradle. Project was built with Gradle 9.5.0,
Android Gradle Plugin 9.3.1, compileSdk 35, minSdk 26.

```sh
gradle assembleDebug           # -> app/build/outputs/apk/debug/app-debug.apk
gradle assembleRelease
```
Install: `adb install -r app/build/outputs/apk/debug/app-debug.apk`

No third-party libraries. 100% on-device; the app has no network code.
