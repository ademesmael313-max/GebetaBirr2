# Personal Gmail crypto-balance sync

GebetaBirr can optionally request Google's `gmail.readonly` OAuth scope and scan balance-related email from Binance, Coinbase, Kraken, Bybit, and OKX. This is a **mailbox-wide read permission**: Google's authorization is not limited to those senders. The app's current implementation only queries balance/portfolio-related messages from those five provider domains, processes message text on-device, and stores parsed exchange/asset labels, amounts, and email dates locally. It never asks for Gmail passwords, does not persist OAuth access tokens in GebetaBirr's own storage, does not save full message bodies, and cannot send mail. Google Play services handles the authorization grant. The app does not access exchange credentials or place trades.

Email-derived amounts are snapshots, **not live exchange balances**. A trade/deposit email is not treated as a balance. The parser only records recognizable per-asset rows in messages that clearly refer to a balance, portfolio, or asset summary; unknown formats are skipped. Each sync checks up to the newest 100 matching messages per exchange. Amounts are shown individually by asset and are not converted into a combined fiat valuation.

## One-time Google setup for personal testing

1. In Google Cloud Console, create/select a project and enable the **Gmail API**.
2. Configure the OAuth consent screen for personal testing (External audience for a personal Gmail account). Under Data access, add the exact `https://www.googleapis.com/auth/gmail.readonly` scope requested by the app. Add the Google account you will use as a test user if the app is in testing mode.
3. Create an **Android OAuth client** for package/application ID `com.gebetabirr.ethiopia` and register the SHA-1 certificate fingerprint used to sign the app (debug and release signatures differ).
4. Install the app on an Android device with Google Play services, then use **Crypto** → **Connect Gmail and scan**. Google will show the requested read-only permission and account-consent flow.
5. If Google reports that the OAuth client is unconfigured, verify the package ID and signing certificate fingerprint in the Cloud project. If Google blocks access because the Gmail scope needs additional review, follow Google's current Gmail API OAuth requirements; don't work around the consent screen by collecting a password or app password.

For a locally generated debug certificate, run `./gradlew :app:signingReport` and use the SHA-1 under the `debug` variant. If the APK came from Google Play, use the **app-signing certificate SHA-1** from Play Console (not the upload-key SHA-1). The OAuth Android client must match the exact installed APK's package and signing certificate. Make sure the Gmail API, consent screen, OAuth Android client, and test-user entry are all in the same Google Cloud project; allow time for Cloud Console changes to propagate before retrying.

If the account chooser closes and returns to Crypto, read the full in-app diagnostic. A Google status `10` points to an Android OAuth package/SHA-1 configuration problem. Status `8` is Google Play services' internal-error status; it is not, by itself, proof that a Gmail scope is missing. Update Google Play services, restart the device, revoke the app's old Google grant, and retry. If status 8 persists, verify the OAuth setup as well. An Android activity result code such as `0` (canceled) or `-1` (OK without result data) is not itself a Google OAuth status; verify the test-user and consent setup and share the displayed code for diagnosis. Do not share access tokens, passwords, or verification codes.

No Gmail password, client secret, API token, or OAuth credential should be added to this repository. GebetaBirr does not write the access token to its own storage; it uses the token in memory for the current scan and lets Google Play services handle the authorization grant. To revoke Google's grant, use **Manage or revoke Gmail access** in the Crypto screen or the Google Account permissions page.

## Privacy and operational notes

- A Gmail sync requires internet access; the bank/SMS features remain on-device, but the app is no longer accurately described as having zero internet access.
- The OAuth scope itself can read all Gmail messages even though the app filters its searches to the five exchange domains. Only authorize an account you control and understand this scope.
- Message bodies are fetched from Google's Gmail API directly by the Android app, parsed locally, then discarded. Only the newest recognized amount for each exchange/asset and the email timestamp are kept in the local Room database.
- Google may treat Gmail read scope as sensitive or restricted and display an unverified-app warning or require additional verification depending on the OAuth project's configuration and distribution. This is intended for the owner's personal use, not public distribution without completing Google's requirements.
- The parser is intentionally conservative. Exchange email layouts change and may not include actual holdings. If your balance emails are not detected, use a redacted example to extend the parser; do not infer current balances from incomplete transaction notifications.
