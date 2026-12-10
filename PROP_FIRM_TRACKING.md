# Prop-firm account tracking

Prop firm appears as a top-level tab in the bottom navigation, directly after Crypto.

GebetaBirr can read the prop-firm (proprietary trading firm) emails inside a Google Takeout export
and turn them into an account tracker: bought accounts, breached accounts, Phase 1 / Phase 2
progress, and a running total of payouts against what you spent.

Nothing is fetched over the network and nothing leaves the phone.

## Where the data comes from

An **import** parses a Google Takeout archive you pick yourself. The archive usually contains
`Takeout/Mail/All mail Including Spam and Trash.mbox`; the reader also accepts a bare `.mbox` file,
individual `.eml` files, and nested `.zip` files. **You do not need to unzip it first.**

The archive is streamed from the file you chose: the original file is copied to the app cache,
read once, and deleted when the import ends. Nothing is permanently extracted to storage, and
attachments are never opened.

## Which emails are used

Only **transactional** mail from a firm on the recognised list is imported:

- purchase receipts (`Order confirmation`)
- account credentials (`[20137862] Phase 1 account details`)
- phase results (`[11608032] Student phase passed`)
- rule breaches (`[20137862] Trading rule breached`)
- payouts (`$51,548 Payout Approved`)

Marketing mail from the same firms is rejected, including giveaways, sales, and free-account
blasts. Messages from every other sender in the export are dropped after their headers, so an
import of a large mailbox stays fast.

The recognised firm list lives in
`app/src/main/java/data/registry/PropFirmRegistry.kt`; add a firm by registering its sender domains
there.

## The opt-in

The importer refuses to run until you grant consent on the import screen. Prop firm is its own
bottom-navigation tab (next to Crypto); open it and choose **Import Gmail data** to reach the
consent gate. The setting is stored in DataStore as `prop_firm_import_consent`.

Withdrawing consent does two things: it stops future imports **and** deletes the prop-firm
accounts, payments, and events already stored on the phone. Your export file and your Gmail
account are untouched.

## What is stored

Three tables, all isolated from the banking tables:

| Table | Holds |
|---|---|
| `prop_firm_accounts` | One row per firm + account reference, rebuilt from the events on every import |
| `prop_firm_events` | Every classified email, keyed by `Message-ID` so re-imports do not double-count |
| `prop_firm_payments` | Purchases, resets, and payouts |

Re-importing the same export (or an overlapping one) is safe: the unique `Message-ID` index means
only genuinely new mail is added, and the account table is always rebuilt from the full stored
event set.

## Totals, and why a price can be missing

The dashboard shows total spent, total payouts, and the net result.

FundingPips sends its price inside the attached PDF receipt, not in the email body, so some
purchases arrive with **no known amount**. Those purchases are counted as bought accounts but are
left out of the spend total, and the dashboard tells you how many are missing a price. Tap a
purchase row to enter the amount you actually paid. No amount is ever guessed.

Payout notices that are only *pending* are recorded as events but never added to the payout total;
only approved or completed payouts count.

## Limits

- The classifier is heuristic. Every rule it applies is visible in
  `PropFirmEmailClassifier.kt`, and the tests in
  `app/src/test/java/com/gebetabirr/ethiopia/data/propfirm/` pin the behaviour on real email
  samples.
- Accounts are grouped by the firm's own account reference. When a firm never sends a reference,
  its events collapse into a single account row for that firm.
- Statements, invoices, and receipts attached to emails are not parsed.

## Build

`.github/workflows/android.yml` builds the debug APK and runs the unit tests on every push and
pull request. compileSdk/targetSdk are 36 (Play requires recent targets for new releases), pinned
to AGP 8.9.x on Gradle 8.11.1 — the Gradle 9.x wrapper this project previously referenced cannot
run AGP 8.x at all.

All prop-firm UI text lives in `res/values/strings.xml` with Amharic translations in
`res/values-am/strings.xml`; the two locales are kept at exact key parity.
