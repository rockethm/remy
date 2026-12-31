# Remy

A reminder app for Android. It is made with medication in mind, and works for anything else that comes back every day.

- **Two kinds of reminder:** a notification, or a full-screen alarm that rings until you answer.
- **Works offline only:** the app has no internet permission, and the build fails if a library ever adds it.
- **No account, no trackers, no Google Play Services.** Your data stays on the phone, and you can back it up to a file.

## Build

You need JDK 17 or newer and the Android SDK.

```sh
./gradlew :core:test            # the rules: schedules, snooze, history
./gradlew :app:installDebug     # build and install on the connected phone
```

## How it is put together

- `core` is plain Kotlin with no Android in it: what is due, when to wake up next, streaks and backups. It is a set of functions from one state to the next, so it is easy to test and could move to iOS.
- `app` is the Android part. `Store` is the only place that changes data. After every change it sets one exact alarm for whatever comes next.
- Doses are written out day by day and never rebuilt, so editing a reminder does not rewrite its past.
- The data is stored where Android can read it before the first unlock. Otherwise a phone that restarts at night would stay silent until you pick it up.

## License

[GPL-3.0](LICENSE), with an [exception](LICENSE-EXCEPTION.md) that allows distribution through app stores. The font, Hanken Grotesk, is under the [SIL Open Font License](licenses/HankenGrotesk-OFL.txt).
