# The full-screen alarm, and how to remove it

Full-screen alarms are an extra ability, not the main way NoteWorky reminds you. The main way is a high-priority notification that stays until you tap Done or Snooze.

## Why it is separate

Since Android 14, Google Play only lets alarm-clock and calling apps keep the `USE_FULL_SCREEN_INTENT` permission. Other apps must remove it or explain why they need it in the Play Console. If Play says no, we remove the module and publish without it.

## How the app finds it

The app never refers to the module's classes. It looks for any screen that answers the action `com.noteworky.action.SHOW_FULL_SCREEN_ALARM` (`FullScreenBridge.installed`). The module sends Done, Snooze and ticks back as broadcasts to `ReminderActionReceiver`, by class name. Both names live in `core/.../ReminderContract.kt`.

So with the module gone:
- "Full screen" disappears from the Alert options.
- Notes already set to Full screen ring as normal notifications.
- Nothing crashes, and nothing else needs to change.

## How to remove it

1. In `app/build.gradle.kts`, delete `implementation(project(":fullscreen-alarm"))`.
2. In `settings.gradle.kts`, delete `include(":fullscreen-alarm")`.
3. Optionally delete the `fullscreen-alarm` folder.

Check with `aapt2 dump permissions app-release.apk`: `USE_FULL_SCREEN_INTENT` should be gone. This was tested on 31 Dec 2026: the app builds with the line removed.

## Pitfalls

- **Even with the permission, Android 14+ users can turn it off per app.** The app checks `canUseFullScreenIntent()` and falls back to a notification, and the Alert sheet shows a button to the setting.
- **When the phone is in use, Android shows a heads-up notification instead of the full screen.** That is Android's rule, not a bug. The sound still rings (alarm channel, insistent flag).
- **It stops ringing after 10 minutes** so a phone left in a drawer does not ring all day. The note stays in Today as overdue.
