# Daftar · دفتر | Private Wealth Notebook

A private notebook for gold, bank accounts, cash and zakat, built with one Kotlin codebase and Compose Multiplatform UI for Android, iOS and desktop.

<a href="https://play.google.com/store/apps/details?id=com.mk.daftar">Get it on Google Play</a>

https://github.com/user-attachments/assets/7442b0a5-9512-4703-84b9-5f27023be419

<details>
<summary>Arabic version</summary>

https://github.com/user-attachments/assets/68415eee-04da-42b3-986c-a640b1221089

</details>

## Screenshots

| Home | Gold | Zakat |
| :---: | :---: | :---: |
| <img src="docs/media/readme/en-home.jpg" width="240" alt="Home in English with net worth, a one-year chart and the gold, bank, investment and cash cards" /> | <img src="docs/media/readme/en-gold.jpg" width="240" alt="Gold in English with pieces valued by karat at the goldsmith sell price" /> | <img src="docs/media/readme/en-zakat.jpg" width="240" alt="Zakat calculator in English with the next Ramadan and a 2.5 percent estimate" /> |

| Prices | Lock | Home in Arabic |
| :---: | :---: | :---: |
| <img src="docs/media/readme/en-prices.jpg" width="240" alt="Prices in English with live gold quotes by karat and the US dollar rate" /> | <img src="docs/media/readme/en-lock.jpg" width="240" alt="Lock screen in English with the PIN keypad" /> | <img src="docs/media/readme/ar-home.jpg" width="240" alt="Home in Arabic with a right-to-left layout and a one-month chart" /> |

## What's inside

Four main screens: Home, Assets, Journal and Settings.

- **Home:** Net worth in EGP at today's prices, with a chart by day, week, month or year. The chart opens on the range you last chose. Category cards for gold, banks, investments and cash open their lists, and the live gold and dollar prices sit below them.
- **Assets:** Gold by karat and net weight, valued at the goldsmith sell price. Bank accounts and cash in EGP or USD, and investment accounts with a value you update yourself. USD balances keep their currency and are converted for totals.
- **Journal:** Private notes, and zakat planning with a 2.5% estimate, the civil Hijri calendar and a record of every payment. Payments never deduct from assets.
- **Settings:** PIN, biometrics, an optional recovery key, auto-lock, theme, language, encrypted file backups and Google cloud backups.

A first-run onboarding picks the language and theme. One tap on the eye icon hides every value on screen.

<details>
<summary>How valuation handles prices and missing data</summary>

Prices fall back from live, to the last cached quote with its time, to a manual price. A pinned manual price wins until removed. A missing price gives an incomplete valuation with the subtotal that is known.

</details>

## English and Arabic

Arabic comes first, with full English support. Arabic uses a full right-to-left layout; numbers and units stay readable inside Arabic text. Switch languages live in Settings or during onboarding.

<img src="docs/media/readme/arabic-rtl.jpg" width="960" alt="Home in Arabic and English side by side with the onboarding language and theme choices" />

## Dark and light themes

Choose light, dark or the system theme. Paper tones, olive accents and brass for gold give Daftar the feel of a notebook. Alexandria carries Arabic text; Rubik handles English and every number.

<img src="docs/media/readme/themes.jpg" width="960" alt="Daftar in light and dark themes, with the Settings screen in Arabic" />

## Privacy and security

- **Encrypted vault:** SQLite encrypted with SQLCipher. A random data key is wrapped by a key derived from your PIN with Argon2id, then sealed by the platform's hardware key: Android Keystore, iOS Secure Enclave or macOS Secure Enclave. Release builds refuse software keys.
- **Unlock:** PIN with persistent backoff after wrong attempts, plus optional fingerprint, Face ID or Touch ID. The app locks in the background and after inactivity.
- **No capture:** `FLAG_SECURE` on Android, a secure-canvas shield on iOS and capture exclusion on desktop keep balances out of screenshots and recordings.
- **Backups:** `.dftar` files use Argon2id and XChaCha20-Poly1305 with a separate password of at least 12 characters. Optional Google cloud backups store only that encrypted file; on Android every change reaches an automatic slot within seconds. Signing in never unlocks the vault.
- **Recovery key:** Optional, shown once and never stored. It replaces a forgotten PIN on the same device and opens backups made after it was set up.

Report security issues privately as described in [SECURITY.md](SECURITY.md).

## Platforms

The shared UI runs on Android 8.0+, iOS 16+ (iPhone and iPad) and desktop (macOS, Windows). Wide desktop windows get a navigation rail and side-by-side details.

<img src="docs/media/readme/platforms.jpg" width="960" alt="Daftar on macOS desktop, a phone-size window and iPhone" />

Cloud backups are available on Android and desktop. Windows release builds refuse to open a vault until TPM protection is implemented.

## Tech stack

| Area | Technology |
| --- | --- |
| Language and UI | Kotlin 2.4.20, Compose Multiplatform 1.12.1 with a custom design system |
| Build | Gradle 9.8, Android Gradle Plugin 9.1, JVM toolchain 21, convention plugins in `build-logic` |
| Android | compileSdk 37, minSdk 26, targetSdk 36; app shell in `:androidApp` |
| iOS | `iosArm64`, `iosSimulatorArm64`; Xcode project in `iosApp/` |
| Desktop | JVM with SQLite3 Multiple Ciphers through JNA and a Swift Secure Enclave helper on macOS |
| Database | Room 2.8 over SQLCipher 4.19, versioned schema and triggers |
| Crypto | libsodium (Argon2id, XChaCha20-Poly1305, X25519) |
| Dependency injection | Koin 4.2 |
| Networking | Ktor 3.6 with OkHttp and Darwin engines |
| Preferences | AndroidX DataStore for non-sensitive settings |
| Background work | WorkManager for automatic cloud backups on Android |
| Cloud | Firebase Auth and Firestore on Android; REST with PKCE Google sign-in on desktop |
| Dates | `kotlinx-datetime` and a civil Hijri calendar in `core:domain` |

## Project structure

```text
androidApp/                            # Android app shell
iosApp/                                # iOS app, Xcode project and CaptureShield.swift
desktopApp/                            # macOS and Windows app shell
shared/                                # App entry point, Koin wiring, vault gate, platform adapters
build-logic/                           # Convention plugins; features may not depend on each other
core/
├── common/, model/                    # Primitives and exact base-10 decimals
├── domain/                            # Valuation, Hijri calendar, zakat rules (no I/O, no clock)
├── security/                          # PIN envelopes, backoff, platform key storage
├── database/, database-driver/        # Room over encrypted SQLite
├── data/, datastore/, network/        # Repositories, preferences, price services
├── backup/, account/, cloud/          # .dftar format, Google sign-in, cloud backups
└── designsystem/, ui/, navigation/    # Theme, components, typed routes
feature/
├── auth/                              # Onboarding, PIN, biometrics, recovery
├── home/, prices/                     # Net worth, chart, live prices
├── assets/, gold/, banks/, cash/, investments/
├── journal/                           # Notes and zakat
└── backup/, cloud/, settings/
```

## Run it

Use JDK 21 and run the commands from the repository root. Android builds require the Android SDK platform 37; iOS builds require Xcode on macOS.

### Android

Install the debug app (`com.mk.daftar.debug`) on a connected device or emulator:

```shell
./gradlew :androidApp:installDebug
```

To build the debug APK:

```shell
./gradlew :androidApp:assembleDebug
```

### Desktop

```shell
./gradlew :desktopApp:run
```

This starts a debug build with its own **Daftar Debug** data directory.

### iOS

Open [iosApp/iosApp.xcodeproj](iosApp/iosApp.xcodeproj) in Xcode. Select the `iosApp` scheme and run it on a simulator or device.

### Tests

```shell
./gradlew spotlessCheck testAndroidHostTest desktopTest iosSimulatorArm64Test
```

Cloud backups need the git-ignored Firebase config described in [docs/firebase](docs/firebase/README.md). Without it the app builds and runs with cloud backups unavailable. See [AGENTS.md](AGENTS.md) for the full verification workflow.

## License

Copyright © 2026 Mahmoud Ibrahim. **All rights reserved.** The source is published for viewing and evaluation only; see [LICENSE](LICENSE). Bundled fonts and libraries keep their own licenses.

## Author

Mahmoud I. Khalil, Senior Mobile Engineer (Android and iOS), Cairo.

- [Portfolio](https://mahmoudibrahimabdulfattah.github.io/)
- [LinkedIn](https://www.linkedin.com/in/mahmoudibrahimabdulfattah/)
- 📧 mahmoudibrahimabdulfattah@gmail.com
