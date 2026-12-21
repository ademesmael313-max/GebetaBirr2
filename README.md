# GebetaBirr

**GebetaBirr** is an Android personal-finance dashboard for Ethiopian bank and mobile-wallet accounts. It turns supported financial SMS alerts into locally stored balance snapshots and transaction history, then keeps that banking ledger separate from optional crypto and prop-firm trackers.

It is a read-and-record tool, not a bank, wallet, exchange, trading terminal, payment processor, or money-transfer service. A manual entry labelled as a transfer records a ledger item only; it does not send money.

## At a glance

| Item | Details |
| --- | --- |
| Android application ID | `com.gebetabirr.ethiopia` |
| Current app version | `1.0.0` (`versionCode` 1) |
| Minimum Android API | 24 |
| Compile and target Android API | 36 |
| UI | Kotlin, Jetpack Compose, Material 3 |
| Local data | Room database and Preferences DataStore |
| Dependency injection | Hilt |
| App languages | English and Amharic |
| Network use | Direct HTTPS requests to a connected crypto exchange; no GebetaBirr application server is configured in this project |

## What the app does

GebetaBirr is organized around three deliberately separate areas:

1. **Banks and mobile wallets** — balances and transaction records parsed from financial SMS alerts, plus entries added or corrected by the user.
2. **Crypto** — read-only balance snapshots from connected exchange accounts, with a separate, manually refreshed Binance activity feed.
3. **Prop firms** — an optional tracker built from a Google Takeout mail archive that the user chooses and imports after granting explicit consent.

These areas do not share a transaction ledger. In particular, crypto activity and prop-firm purchase or payout records are not bank transactions.

## Main features

### Bank and mobile-wallet dashboard

The Home screen presents bank and wallet account cards, with a detail page for each provider. Cards show the locally recorded balance and account mask, and the user can hide balances on screen. Multiple accounts can be browsed as a horizontal card pager or expanded into an account list.

A displayed balance is a snapshot read from a supported SMS alert. It is not fetched from a bank API and is not guaranteed to be current. The parser prefers a newer message when updating a balance so an older message found during an inbox scan does not replace a newer snapshot.

#### Supported providers

The current registry contains 25 banks and 6 mobile wallets.

**Banks:** Commercial Bank of Ethiopia, Bank of Abyssinia, Awash Bank, Dashen Bank, Cooperative Bank of Oromia, Hibret Bank, Zemen Bank, Nib International Bank, Wegagen Bank, Oromia Bank, Abay Bank, Amhara Bank, Enat Bank, Bunna Bank, Berhan Bank, Lion International Bank, Siinqee Bank, Tsehay Bank, Ahadu Bank, Hijra Bank, ZamZam Bank, Global Bank Ethiopia, Addis International Bank, Gadaa Bank, and Goh Betoch Bank.

**Mobile wallets:** telebirr, M-PESA, CBE Birr, Amole, Kacha, and HelloCash.

Sender aliases and parsing rules are maintained in `app/src/main/java/data/registry/BankRegistry.kt` and `app/src/main/java/data/sms/EthiopianSmsParser.kt`. Institution marks are bundled only to identify the providers. Their respective owners retain their trademarks; GebetaBirr is not endorsed by or affiliated with those providers. See [BANK_LOGO_ASSETS.md](BANK_LOGO_ASSETS.md) for asset-source and license details.

### SMS import and transaction review

With SMS permission granted, the app can:

- Scan the existing inbox when the user requests a scan from Home or Settings.
- Process a new incoming SMS using the Android SMS broadcast receiver.
- Recognize supported bank and wallet senders, transaction direction, amount, balance, timestamp, account mask, and available counterparty information.
- Keep the original SMS text with an imported transaction so the user can inspect its source.
- Place uncertain financial messages in a review queue instead of silently treating an ambiguous amount or direction as certain.
- Let the user approve, correct, or dismiss a suggested SMS import.

The parser is rule-based and bank message templates can change. Inbox scanning is limited to relevant financial senders and matching financial content, but a message that cannot be confidently read may require review or manual correction. A successful scan is not proof that every historical alert was present or parsed.

An optional **Capture bank alert notifications** setting can use Android notification-listener access. Android access may expose notifications from any app to the listener service; GebetaBirr parses and stores only matching financial alerts. This setting is separate from SMS inbox access and can be disabled in Settings or Android system settings.

### Transactions

The Transactions screen provides a unified view of the locally stored bank and wallet ledger. It supports:

- Text search across transaction details.
- Filtering by income or expense and by provider.
- Sorting by amount, with newest-first ordering as the default.
- Editing or correcting a saved transaction.
- Opening the original SMS text attached to a transaction.
- Reviewing messages that need a decision before import.

GebetaBirr may identify internal transfers for display, but the transaction list remains a user-maintained record rather than an official bank ledger.

### Manual entries and receipt reference

The Home quick-action dial provides manual entry, a transfer-labelled entry shortcut, and a receipt-photo reference flow. Manual entries record a credit or debit against the selected provider and update the local account snapshot. They do not cause an external bank or wallet operation.

On supported Android versions and devices, the manual-entry form can request microphone permission and use Android on-device speech recognition to prefill a draft. Voice recognition is optional; the user can always enter or correct the values manually. If on-device recognition is unavailable, the standard form remains usable.

The receipt camera action captures a temporary preview to help the user while entering a transaction. It does not perform receipt OCR and does not automatically create a transaction from the image.

### Account detail and exports

A provider detail screen shows the account mask, saved balance, transaction history, and monthly credit and debit totals. The user can create local statement files in PDF or Excel `.xlsx` format. The PDF and Excel outputs are generated from the records on this device, include the provider identity and transaction details, and are **not official statements issued by the bank or wallet provider**.

Settings also provides a CSV export for transaction history. Files are saved through the Android document picker to a location chosen by the user.

### Crypto balances

The optional Crypto area keeps exchange balances in separate exchange cards and detail screens. Supported exchanges are:

- Binance
- Coinbase
- Kraken
- Bybit
- OKX

Connections use dedicated **read-only API credentials**. Create keys at the exchange with only the permissions required to read balances and, for Binance activity, account history. Do not enable trading, transfers, or withdrawals. The app does not place trades.

Exchange calls go directly from the phone to the selected provider over HTTPS. API credentials are encrypted with AES-GCM using a non-exportable Android Keystore key and are stored on the device. The user can test, replace, or disconnect a key in **Settings → Connections → Exchange API connections**.

Balances are on-device snapshots refreshed on request, not a live ticker. Binance is currently the only exchange with activity-history sync. Its manually requested feed covers supported deposit, withdrawal, fiat, and Binance Pay activity, subject to exchange API limits and history windows. It does not include spot order or trade fills. The other exchanges currently provide balance snapshots only. Crypto records stay separate from bank transactions. See [CRYPTO_EXCHANGE_SETUP.md](CRYPTO_EXCHANGE_SETUP.md) for key setup, endpoint scope, and limitations, and [CRYPTO_EXCHANGE_LOGOS.md](CRYPTO_EXCHANGE_LOGOS.md) for exchange-icon attribution.

The Crypto feature can be hidden from Settings. Hiding it does not delete its saved balances or API connections.

### Optional prop-firm tracker

The Prop firm tab is a separate, opt-in feature. It does not sign in to Gmail or fetch mail over the network. The user selects a Google Takeout ZIP through the Android file picker; the importer reads registered-firm messages from the archive on the phone, extracts supported PDF receipt text, stores normalized events in separate Room tables, and removes its temporary working copy when the import finishes.

The reader supports a Takeout archive containing an MBOX mailbox, nested ZIP archives, and EML files inside the archive. It filters for sender domains in `app/src/main/java/data/registry/PropFirmRegistry.kt`. Re-importing overlapping exports is designed to avoid duplicate messages by using the source email key.

Import is blocked until the user grants consent in the import flow. Withdrawing consent removes the saved prop-firm accounts, events, and payments created from imported data. The import screen also provides progress, cancellation, re-import, and clear-data controls.

The registry currently includes FundingPips, FTMO, Alpha Trader / Alpha Funded, The5ers, FundedNext, FundingPips Ultra, FundedPips, Alpha Capital Group, BrightFunded, Instant Funding, Funded Trading Plus, E8 Markets, Ment Funding, FundingTicks, Goat Funded Trader, Blueberry Funded, HYRO Trader, Fintokei, RedXFunder, OANDA Prop Trader, GFT Funding, Equity Edge, and FundedTrader. **Equity Edge is included** and both `equityedge.io` and `equityedge.co.uk` are registered domains.

The dashboard is split into five short sections rather than one continuous list: **Overview**, **Firms**, **Money**, **Accounts**, and **Mail**. It includes account phases and status, breaches, spend and payout summaries, missing purchase amounts, firm comparisons, a net-equity curve, monthly spending, payout-window estimates, and a separate view of excluded marketing mail. Firm tiles use brand-coloured monograms; the dashboard includes animated entrances and data visualizations.

Purchase amounts are taken only from a stated amount or a readable purchase-receipt PDF total. If the amount cannot be read, it remains unknown rather than being guessed. A user can enter a known amount manually. Pending or announced payout figures are kept separately and excluded from the confirmed-payout total until verified. Ads, Spam-tagged mail, Promotions mail, and payout stories about other traders belong in the marketing or excluded-mail view and must not become purchase or payout income.

> **Prop-firm data-quality issue:** the current classifier and unit tests still treat some Alpha Trader / Alpha Funded messages with a subject such as `Payout Approved` as a payout. The product rule is stricter: Alpha Trader / Alpha Funded mail must never create a purchase or payout record, and income must be supported by an actual paid transfer rather than an approval alone. This code and its tests need to be aligned with that rule before Alpha totals can be relied on. The classifier is heuristic in all cases, and payout-window calculations describe configured rules rather than guaranteeing a firm payment.

See [PROP_FIRM_TRACKING.md](PROP_FIRM_TRACKING.md) for deeper implementation notes. Read the data-quality issue above alongside any older examples in that document.

### Settings, appearance, and app lock

Settings includes:

- System, light, and dark appearance modes.
- English and Amharic language selection.
- A control to hide or show the Crypto tab and cards.
- Exchange API connection management.
- Optional app lock with a four-digit PIN and biometric authentication where supported by the device.
- Optional notification capture, inbox rescan, CSV export, demo data, and local data clearing.

The PIN gate is an app access control, not a claim that the local Room database is separately encrypted. Exchange API credentials have their own Keystore-backed encryption.

## Privacy, permissions, and data handling

GebetaBirr is designed to keep its finance data on the device. The project has no application backend, user account system, or cloud-sync feature. The Crypto integration is the exception for network traffic: a connected exchange receives direct HTTPS API requests from the phone. A prop-firm import reads only the file selected by the user and does not contact Gmail.

| Access | Why it is used | When it is needed |
| --- | --- | --- |
| `READ_SMS` | Scan relevant existing SMS alerts into the local ledger | When the user grants SMS access and requests a scan |
| `RECEIVE_SMS` | Parse supported new financial SMS alerts | When the user grants SMS access |
| Android notification-listener access | Optionally inspect notifications for matching financial alerts | Only after the user enables notification capture in Settings and grants system access |
| `INTERNET` | Contact a connected crypto exchange API | When the user connects or refreshes an exchange |
| `USE_BIOMETRIC` | Offer biometric unlock for the optional app lock | When the user enables app lock and the device supports authentication |
| `RECORD_AUDIO` | Dictate a manual transaction draft with on-device recognition where available | Requested only when the user taps voice entry |

Microphone and telephony hardware are optional in the manifest. The app can still be installed on devices without either feature, with the relevant functions unavailable.

Local bank accounts, transactions, SMS review items, crypto snapshots, and supported crypto activity are stored in the app database `gebeta_birr.db`. App preferences use Preferences DataStore. Prop-firm data has separate account, event, and payment tables and a separate repository; it is not merged into the bank ledger.

Data controls are scoped by feature:

- **Settings → Clear All Data** clears locally stored bank and wallet accounts, transactions, pending SMS reviews, crypto balances, and crypto activity. It does not change bank or exchange accounts and does not delete saved exchange API credentials.
- **Crypto → Clear local data** clears crypto snapshots and activity; disconnecting an exchange removes its saved key from this device.
- **Prop firm → Withdraw consent** deletes imported prop-firm accounts, events, and payments. The original Takeout export and Gmail account are not changed.
- The manifest sets `allowBackup` to `false`.

The standard finance database is app-private local storage. This documentation does not claim that the full database is encrypted. Exported files are copied to the destination selected by the user and then follow the privacy controls of that destination.

## Localization and interface conventions

English resources live in `app/src/main/res/values/strings.xml`; Amharic resources live in `app/src/main/res/values-am/strings.xml`. The two resource files currently have matching key sets. Any new user-visible Android text must be added to both files, with the same resource key and equivalent meaning. Do not add new visible copy directly in Kotlin when a string resource should be used.

The visual system uses Material 3, provider artwork for banks and wallets, exchange icons, animated cards, and a spring-gliding bottom navigation indicator. Supporting motion sheets in `design/` are specifications only; they do not by themselves mean that the storyboarded pull-to-refresh or liquid slingshot animations are implemented in the app:

- [Home to Search liquid-navigation storyboard](design/liquid-navigation-storyboard.svg)
- [Springy elastic pull-to-refresh storyboard](design/springy-elastic-slingshot-storyboard.svg)

## Architecture

The repository is a single Android application module, `:app`, organized around presentation, domain, and data responsibilities:

```text
app/src/main/java/
  com/gebetabirr/ethiopia/   Application class, Activity, UI theme
  presentation/              Compose screens, components, navigation, ViewModels
  domain/                    Models, repository contracts, pure parsing and analytics logic
  data/                      Room entities and DAOs, parsers, repositories, API clients
  di/                        Hilt modules, database provider, repository bindings
  util/                      Currency, date, notification, and export helpers
app/src/main/res/
  values/                     English resources
  values-am/                  Amharic resources
  drawable-nodpi/             Bank and wallet artwork
  drawable/                   Vector app, social, and exchange icons
app/src/test/                 JVM unit tests
```

Important implementation areas:

- **Presentation:** Jetpack Compose screens, Navigation Compose, Material 3, screen-scoped ViewModels, coroutines, and `StateFlow`.
- **Domain:** finance and prop-firm models, repository interfaces, SMS/voice parsing, financial and prop-firm analytics.
- **Data:** Room DAOs and entities, SMS broadcast and inbox scanning, notification listener, exchange API client, and the local Takeout importer.
- **Persistence:** Room database schema version 14 and migrations; Preferences DataStore for user settings.
- **Dependency injection:** Hilt with KSP compiler processing.

The prop-firm feature must remain an isolated opt-in module. Its current schema path preserves `MIGRATION_10_11` for retired-table cleanup and introduces the current tables after that migration. Startup also calls `clearRetiredFeaturePreferences()` to remove obsolete feature preferences. Do not remove or bypass those migration and cleanup paths when editing prop-firm code.

## Build and run

### Requirements

- Android Studio with Android SDK Platform 36 and Build Tools 36.
- JDK 17.
- Gradle is supplied through the checked-in wrapper; the wrapper uses Gradle 8.11.1.

Open the repository root in Android Studio, allow Gradle sync to complete, choose the `app` run configuration, and run on an Android device or emulator. The app has a minimum SDK of 24.

From a shell at the repository root:

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

On Windows, use `gradlew.bat` with the same tasks. A successful debug build writes the APK to:

```text
app/build/outputs/apk/debug/app-debug.apk
```

The release build enables code minification and resource shrinking. Release signing configuration is not included in the checked-in app build file.

## Tests and continuous integration

The JVM test suite covers:

- Ethiopian bank and wallet SMS parsing.
- Carrier and service-balance SMS filtering.
- Voice-entry phrase parsing.
- Financial insights.
- Prop-firm email classification, PDF text extraction, receipt parsing, and analytics.

Run the unit tests with `./gradlew testDebugUnitTest`. The GitHub Actions workflow at [`.github/workflows/android.yml`](.github/workflows/android.yml) runs the unit tests and builds the debug APK for pull requests into `master`, pushes to `master`, and manual workflow dispatch. It uses JDK 17 and ensures Android SDK Platform 36 is available.

## Repository reference documents

- [Bank and wallet artwork sources](BANK_LOGO_ASSETS.md)
- [Crypto exchange icon sources](CRYPTO_EXCHANGE_LOGOS.md)
- [Crypto API setup and supported activity scope](CRYPTO_EXCHANGE_SETUP.md)
- [Prop-firm import and analytics notes](PROP_FIRM_TRACKING.md) — check the policy warning in this README before relying on Alpha Trader / Alpha Funded purchase or payout totals.
- [Motion design specifications](design/)

## Important limitations

- SMS parsing depends on message formats provided by each institution and may need correction when a sender changes its template.
- Balances are snapshots derived from local SMS, not a live bank connection.
- PDF and Excel statements are locally generated summaries and are not official provider statements.
- Crypto API coverage is read-only; Binance activity history is limited by supported endpoints, exchange permissions, result caps, and request windows. The other exchanges currently show balances only.
- Prop-firm email classification is heuristic. Unknown purchase prices remain unknown, pending amounts are not confirmed payouts, and configured payout-cycle dates are estimates rather than guarantees.
- The Alpha Trader / Alpha Funded classifier behavior described above conflicts with the product rule and must be corrected before those email-derived totals are trusted.
- This project does not provide financial, tax, investment, trading, or payout advice.
