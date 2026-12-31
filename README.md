# NoteWorky

An Android notes app built from quality-of-life ideas in other apps. Version one covers user stories 1 to 14 (see `docs/STORIES.md`).

<p>
<img src="docs/screenshots/1-home.png" width="200">
<img src="docs/screenshots/2-shopping-note.png" width="200">
<img src="docs/screenshots/4-two-tag-note.png" width="200">
<img src="docs/screenshots/6-item.png" width="200">
</p>

## How a note works

Every note has the same five parts, whatever it is for:

1. **Tags**: any of #Shopping, #Task and #Appointment, picked when you create the note. None gives a plain note.
2. **Slot row**: When, Repeat, Alert. Always in the same place. Tags decide what they mean ("Buy by", "Due on", "Starts at").
3. **Primary cards**: one per tag, stacked in tag order. Shopping shows the price estimate and stores; Task shows the due date and Done; Appointment shows time, place and booking IDs.
4. **Blocks**: text, checklist lines, files, people, booking IDs, in any mix.
5. **Toolbar**: Checklist, Text, Attach, People, Past items.

## Project layout

| Module | What it holds | Why separate |
|---|---|---|
| `core` | Plain Kotlin rules: repeat dates, money parsing, reminder times, buy-again ranking, auto tags | Tested in milliseconds without Android |
| `app` | Room database, screens (Jetpack Compose), notifications, alarms | The Android app |
| `fullscreen-alarm` | The full-screen alarm screen and its permission | Removable if Google Play rejects it, see `docs/FULL_SCREEN_ALARM.md` |

More detail, including the database rules that keep it ready for sync, is in `docs/ARCHITECTURE.md`.

## Build and test

Needs JDK 17 or newer and the Android SDK (compile SDK 37.2). Android Studio sets both up.

```
./gradlew :core:test                 # logic tests, no Android SDK needed: ./gradlew -PcoreOnly :core:test
./gradlew :app:testDebugUnitTest     # database and screen tests (Robolectric)
./gradlew :app:assembleDebug         # installable APK in app/build/outputs/apk/debug
```

The screen test also saves PNGs of each screen to `app/build/screens`.

Minimum Android version: 8.0 (API 26).
