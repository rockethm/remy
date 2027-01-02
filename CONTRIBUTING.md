# Contributing

To report a bug or suggest something, [open an issue](https://github.com/rockethm/remy/issues). Code is welcome as a pull request. It is accepted under the [GPL-3.0](LICENSE) with its [exception](LICENSE-EXCEPTION.md).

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
