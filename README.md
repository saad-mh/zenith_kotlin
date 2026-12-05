# Zenith

An offline personal money tracker for Android: spending, income, budgets and who owes whom.
Everything stays on the device and there is no account. The app goes online only to update itself.

| Overview | Insights | Budgets | Settings |
|---|---|---|---|
| ![Overview](docs/screenshots/overview.png) | ![Insights](docs/screenshots/insights.png) | ![Budgets](docs/screenshots/budgets.png) | ![Settings](docs/screenshots/settings.png) |

See [CHANGELOG.md](CHANGELOG.md) for what is in each release.

## Updates

**Settings > About > Check for updates** looks at the latest GitHub release, and **Check weekly** (off until
you switch it on) does so by itself. For a newer version, **Download** opens the APK in your browser; open the
file and choose Install. Android may ask to allow installs from the browser, Google Play Protect may ask to
scan the file, and Android refuses anything signed with another key. Zenith itself holds no permission to
install apps. Versions before 2.3 have no update check: install 2.3 by hand.

## Import from SMS

Optional. **Settings > Import > Import from SMS** reads bank messages on the phone when you press Scan and
adds only what you tick. Message text is never stored or exported. Sharing or pasting a single message works
without any permission.

Android may block the SMS permission for an app installed from an APK file. If it does:

1. Open **Settings > Apps > Zenith** (or the app's **Open App info** button).
2. Tap the ⋮ menu and choose **Allow restricted settings**.
3. Under **Permissions**, allow **SMS**.

## Build

Needs JDK 21 and the Android SDK (platform 36.1). Android 12 or newer to run.

```bash
./gradlew testDebugUnitTest
```

```bash
./gradlew assembleDebug
```

Debug builds add **Settings > Debug > Add random test data**. It is not compiled into release builds.

### Versions
The version is `major.minor.build`, for example 2.1.7, kept in `version.properties`.

- `major` and `minor` name the release. Raise them by hand when you publish one: 2.1, 2.2, 2.3.
- `build` goes up by one with every APK or bundle build and never starts over. Commit the file when it
  changes. Pass `-PkeepVersion` to build the number already there.

### Release signing
Create a key once, and keep it and its passwords safe: an app update must be signed with the same key.

```bash
keytool -genkeypair -v -keystore zenith-release.jks -alias zenith -keyalg RSA -keysize 4096 -validity 10000
```

Then create `keystore.properties` next to this file (both files are ignored by git):

```properties
storeFile=zenith-release.jks
storePassword=your-store-password
keyAlias=zenith
keyPassword=your-key-password
```

```bash
./gradlew assembleRelease -PkeepVersion
```

Without `keystore.properties` the release APK is built unsigned.

### Publishing a release
Set `major` and `minor`, build once so `build` goes up, add the `## major.minor` section to the changelog,
commit and merge. Then, on an up to date `master`:

```bash
scripts/release.sh
```

It tests, builds the signed APK, writes `latest.json` (which installed apps read) and publishes both.
`scripts/release.sh --dry-run` stops before publishing.

### Screenshot tests
`./gradlew testDebugUnitTest -Proborazzi.verify` compares against `app/src/testDebug/screenshots`
(recorded on macOS); `-Proborazzi.record` rewrites them.

## Layout

One `app` module: `ui/` (Compose screens and ViewModels), `domain/` (rules, use cases, repository
interfaces), `data/` (Room, DataStore, export and backup) and `di/` (Hilt). Amounts are `Long` paise.
Balances and totals are derived from the transactions, never stored.

## Stack
Kotlin, Jetpack Compose, Room, DataStore, Hilt, Navigation Compose. Charts are drawn on Compose Canvas.
Icons are [Lucide](https://lucide.dev); the font is Work Sans.
