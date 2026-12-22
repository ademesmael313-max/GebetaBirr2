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
- payout notices with transfer evidence (`Your $51,548 Payout Has Been Sent`)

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

Some firms send the price only inside an attached PDF receipt, never in the email body.
FundingPips is the clearest case: its order confirmation says "we are pleased to confirm the
receipt of your payment" and puts the actual figure in `receipt.pdf`.

Those attachments are now read (`PdfTextExtractor` -> `PropFirmReceiptParser`), on device, during
the same import pass:

- the **Total Amount** line is the price, because that is what left the account;
- the list price above it is **not** the price, and neither is the discount. A real FundingPips
  receipt reads `5K Two Step Phase 1 $36.00`, `GOAL20 Discount Code -$6.97`, `Total Amount $29.03`
  - the spend recorded is $29.03;
- the account size comes from the line item (`5K` -> $5,000), so a purchase can be tied to the
  account it bought;
- a receipt with no total line, no text layer (a scan), or a corrupt stream yields **no amount**.
  Nothing is guessed from a partial reading.

An amount that came from a receipt is marked `amountSource = "RECEIPT"` (Room v14) and the payment
row says *Read from the receipt PDF*, so an automatic reading is never mistaken for a figure the
firm or the user stated. Only purchases and resets can be priced from an attachment - a payout
figure is always taken from the mail itself.

If no receipt is attached or it cannot be read, the purchase keeps **no known amount**: it counts
as a bought account, is left out of the spend total, and the dashboard says how many are missing a
price. Tap a purchase row to enter the amount you actually paid.

Payout notices that are only *pending* or *approved* are not confirmed income. An announced amount
is kept separately as unconfirmed; only evidence that the transfer was sent, paid, or completed
counts toward confirmed payout totals.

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

## Payouts vs advertising

A prop firm sends two very different kinds of mail from the same domain, and only one of them is
money. The classifier now decides on the subject line before anything is counted:

**Counted as a payout** (`PropFirmEventKind.PAYOUT` + `PropFirmPaymentKind.PAYOUT`)

- `$51,548 Payout Has Been Sent`
- `Your Futures Payout Has Been Sent`
- `Your $6,761,315.00 Payout Has Been Sent`
- `Your payout has been sent` / `Payout Completed`

An approval alone (for example, `Payout Approved`) is not transfer evidence. If another firm states
an amount in an approval-only notice, it is kept as an unconfirmed announcement and excluded from
confirmed totals. Alpha Trader / Alpha Funded mail is never persisted as a purchase or payout,
even when it looks like a receipt or a payout notice.

**Never counted as income**

| Subject | Why |
| --- | --- |
| `Top 5 Payouts of the Week + 30% Off Inside!` | marketing proof using other traders' results |
| `Top 5 Payouts of May + June Offers Inside` | marketing |
| `$3,244,807 Paid Out` | firm-wide total |
| `$3.3M+ Rewarded Last Week from FundedNext` | firm-wide total |
| `$3,000,000+ Paid Out This Year` | firm-wide total |
| `One payout, huge impact` | marketing |
| `This week's payout hall of fame` | marketing |
| `The secret recipe for payouts` | marketing |
| `What happens after your payout?` | marketing |
| `From doubt to payout` | marketing |
| `The Only Thing Standing Between You and Your Payout...` | marketing |
| `Alert: your payout's missing` | unpaid |
| `Your first payout, on demand` | unpaid |
| `Weekly Competition Closing Soon & Payouts` | marketing |
| `His first payout in 4 years came after he broke the rules` | someone else's payout |
| `My Last Prop Firm Payout... And What's Next` | someone else's payout |
| `We paid our first trader. What's stopping you?` | someone else's payout |
| `Your $482,490 In Payouts` | running total; the individual receipts are already in the ledger |

Two more guards:

- **Spam stays out.** Takeout writes the mailbox's own labels to `X-Gmail-Labels`. A firm's bulk
  sender (`info@alphatraderfutures.com` via Klaviyo, for example) files into Spam and Promotions,
  so those messages are dropped instead of being read as account notices.
- **A `PAYOUT` event is not income until an amount is known.** The payout list is now editable, the
  same way purchases are, so an announced-but-unconfirmed payout can be entered by hand. The
  summary totals only real money: `payoutsUsd` sums what is actually recorded.

## Firms

`EQUITY_EDGE` ("Equity Edge") is registered against both `equityedge.io` (client area, support) and
`equityedge.co.uk` (marketing sender), because mail arrives from both.

## Tests

`PropFirmEmailClassifierTest` covers every subject in the tables above, plus spam filtering and the
Equity Edge domain mapping.

## Ads are a separate bucket

Marketing from a registered firm is no longer thrown away. It is classified as
`PropFirmEventKind.AD` and shown in its own **Marketing, not counted** section, so the exclusion is
auditable instead of invisible.

A mail is an ad when any of these hold:

1. the mailbox filed it as `Spam`;
2. Gmail filed it under `Category Promotions`;
3. its subject contains pitch wording (`% off`, `flash sale`, `giveaway`, `buy 4`, `cyber monday`,
   `countdown`, `standing between you`, ...);
4. it mentions a payout, is *not* a confirmed payout, and carries no account reference — this is
   what catches `Top Payouts of the Week` and `What happens after your payout?`.

## Announced vs confirmed payouts

A payout figure that a mail states without confirming the transfer is stored as a payment row with
`amountUnconfirmed = true`. It appears under **Announced, not confirmed**, is excluded from
`PropFirmSummary.payoutsUsd`, and is promoted to a real receipt the moment the user taps it and
enters the amount received.

Room schema v12 → v13 adds `prop_firm_payments.amountUnconfirmed INTEGER NOT NULL DEFAULT 0`.

## Marketing-only firms are named, not hidden

`PropFirmSummary.marketingOnlyFirms` lists firms that sent marketing but never an account email.
They have no account row — correctly — so the dashboard names them in a card explaining that only
marketing arrived. This is why **Equity Edge** is visible in the app even though the mailbox
contains nothing but campaign blasts from `equityedge.io` and `equityedge.co.uk`.

Accounts are only built from events that have an account reference or are more specific than
`OTHER`, so a generic ad can never fabricate a placeholder account.

## Dashboard

- Totals card adds an unconfirmed-payout banner.
- New sections: announced payouts, marketing-only firms, ads excluded.
- Removed the last two hardcoded English labels (`Active`, `Passed`); 327 strings in both locales.

## P&L analytics (`PropFirmAnalytics`)

Four derived views, all pure arithmetic over the imported mail — no network, no estimation. A
number that cannot be known is `null`, never guessed.

**Breakeven card** — `netUsd`, plus:
- *cost per funded account* = total spend ÷ accounts that reached `FUNDED` (answers whether four
  cheap challenges beat one expensive one);
- *accounts in play* — money committed, not yet lost;
- *best payout* and which firm paid it;
- a note when purchases with no stated price are excluded.

**Firm leaderboard** — one row per firm, ranked by net result, with bought/funded counts, money in
vs out, and a pass-rate bar. `lossFirms` isolates firms that took money and paid nothing; the worst
is surfaced first because that is the sentence worth reading.

**Equity curve** — cumulative net over time, one point per payment. Spend pulls down, confirmed
payouts push up. Unconfirmed payouts and unknown amounts are skipped.

**Payout windows** — per firm cycle (`PayoutRule`): Equity Edge 14 days, FTMO/FundedNext/The5ers/
E8/Goat/Blueberry/FTP 14 days, FundingPips on-demand (0). The clock starts at the first payout, then
the funded event, then the account's last event. Windows are `ELIGIBLE`, `WAITING` (with days
remaining and expected arrival), or `NOT_FUNDED`. A breached or unfunded account gets no window.

Wired through `PropFirmRepository.observeInsights()`, rendered by `PropFirmDashboardCards.kt`, and
covered by `PropFirmAnalyticsTest` (15 tests).

> The payout cycle is what the firm publishes, not a guarantee. The card says so on screen.
