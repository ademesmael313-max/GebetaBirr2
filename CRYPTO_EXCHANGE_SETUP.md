# Crypto exchange setup

GebetaBirr reads crypto balances directly from the supported exchanges. Binance, Coinbase, Kraken, Bybit, and OKX are shown as separate exchange cards; bank transactions remain in the separate Transactions section.

## Connect an exchange

1. Open **Settings → Connections → Exchange API connections**. This Settings entry is the only place to add, replace, or remove exchange API credentials.
2. Create a dedicated API key in the exchange's own security/API settings.
3. Grant only the read-only permissions needed to read balances and, for Binance, activity history. Never enable trading, transfers, or withdrawals. Use any available IP restrictions and other exchange-side security controls.
4. Enter the key in the app's exchange connection screen and test the connection. Never paste API keys, secrets, passphrases, private keys, or account passwords into chat.

Requests go directly from the phone to the selected exchange over HTTPS; GebetaBirr does not proxy them through its own server. API credentials are encrypted with Android Keystore and stored on the device. Disconnecting an exchange removes that saved key from this phone.

## Balances and activity

Balances are on-device snapshots, not a live ticker. Refresh a connected exchange from Crypto to request current balances. Each exchange remains its own card and detail screen.

Crypto activity is separate from bank transaction history. Binance is the only exchange with activity-history sync implemented. Sync it manually from the Binance activity section. Supported history includes crypto deposits and withdrawals, fiat deposits and withdrawals, fiat buys and sells, and Binance Pay activity; spot order/trade fills are not included. Other supported exchanges currently provide balance snapshots only.

Binance history uses signed read-only requests to `/sapi/v1/capital/deposit/hisrec`, `/sapi/v1/capital/withdraw/history`, `/sapi/v1/fiat/orders`, `/sapi/v1/fiat/payments`, and `/sapi/v1/pay/transactions`. History windows and endpoint result caps apply, so the feed is not guaranteed to be a complete lifetime record. Sync runs only when requested because some endpoints, especially fiat-order history, have significant API request weight.

The local history stores normalized transaction records rather than raw API payloads. Clearing local app data removes saved crypto balances and activity, but does not disconnect exchange keys or change anything in exchange accounts. To remove a key, use **Settings → Connections → Exchange API connections** and disconnect that exchange.
