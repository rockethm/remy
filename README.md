# Remy

A reminder app for Android. It reminds you of anything, once or again and again: a phone call, drinking water, a walk, the plants, an appointment or a medication.

- **Two kinds of reminder:** a notification, or a full-screen alarm that rings until you answer.
- **Works offline:** it only goes online to look for updates on GitHub, and only after you allow it. That is off at first, and one switch in Settings turns it off again.
- **No account, no trackers, no Google Play Services.** The build fails if a library adds a permission. Your data stays on the phone, and you can back it up to a file.

## Build

You need JDK 17 or newer and the Android SDK.

```sh
./gradlew :core:test            # the rules: schedules, snooze, history
./gradlew :app:installDebug     # build and install on the connected phone
```

## How it is put together

- `core` is plain Kotlin with no Android in it: what is due, when to wake up next, streaks and backups. It is a set of functions from one state to the next, so it is easy to test and could move to iOS.
- `app` is the Android part. `Store` is the only place that changes data. After every change it sets one exact alarm for whatever comes next.
- `Updates` is the only code that goes online. It reads the latest GitHub release and takes its first `.apk`, so each release needs one, signed with the same key. The first plain line of the release notes is shown in the app.
- **Releases** are made by [a GitHub job](.github/workflows/release.yml). To publish a version, raise `versionName` and `versionCode` in `app/build.gradle.kts`, give it a section in [CHANGELOG.md](CHANGELOG.md) and merge to `main`. The signing key is kept in the secrets of the `release` environment, which only `main` can use.
- Every time a reminder is due is written out day by day and never rebuilt, so editing a reminder does not rewrite its past.
- The data is stored where Android can read it before the first unlock. Otherwise a phone that restarts at night would stay silent until you pick it up.

## License

[GPL-3.0](LICENSE), with an [exception](LICENSE-EXCEPTION.md) that allows distribution through app stores. The font, Hanken Grotesk, is under the [SIL Open Font License](licenses/HankenGrotesk-OFL.txt).
