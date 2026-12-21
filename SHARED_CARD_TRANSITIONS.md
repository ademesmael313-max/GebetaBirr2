# Shared card transitions

Navigation shared-card expansion is hosted by one `SharedTransitionLayout` around the app's `NavHost` in `presentation/navigation/AppNavGraph.kt`. Each participating navigation destination passes a `SharedCardTransitionContext` containing that layout scope and the destination's `AnimatedVisibilityScope`. Navigation endpoints must stay under this same layout; shared keys do not match across separate layouts. `AccountDeckFanOut` also owns a nested, local `SharedTransitionLayout` for the Home-only pager/list morph, with a separate key namespace so its geometry transition cannot collide with navigation keys.

## Home account carousel and expanded list → provider detail

- `HomeScreen` passes the selected account's database ID, bank code, and current hidden-balance preference to the detail route. The pager uses account IDs as stable page keys.
- Carousel pages keep identity-scoped elements attached while the pager moves, so an in-flight transition does not lose its source when selection changes. When **View all** is expanded, the carousel opts out and each stable-ID list row becomes the source instead, preventing two source elements from competing for the same account key.
- `BankDetailViewModel` reads `accountId` and `balancesHidden` from `SavedStateHandle`; it selects that exact account (rather than the first account at the provider) and continues observing the persisted privacy preference.
- `SharedCardKeys.provider*` scopes the card, official logo artwork, provider name, mask, and balance to the account ID. `displayAccountMask` is shared by both source layouts and the detail header so a mask is never replaced with raw account digits during motion.

## Home account pager ↔ expanded account list

- `AccountDeckFanOut` owns the pager state and keeps the selected account index when changing modes. The selected account is the first expanded row and remains the pager anchor when the list gathers back.
- A nested local shared-transition layout morphs only the selected card/row pair. Other rows are lazy and stagger only while in the viewport (40 ms between rows); hidden-balance state is passed directly to both endpoints.
- The outer NavHost transition keys remain enabled only for the active mode, so a provider-detail navigation source never competes with the local fan-out pair. Expanded list timestamps use localized string resources.

## Crypto exchange card → exchange detail

- `CryptoExchangeCards` uses stable exchange-code pager keys and identity-unique element keys for each exchange. Keeping the modifiers attached as pages move prevents a swipe from detaching an in-flight source; only the destination with the same exchange key can match. If a partially visible card is tapped, it is brought to the selected page before navigation.
- The exchange code, current hidden-balance value, and source namespace (`home` or `crypto_balances`) are carried to the detail destination. The destination's `CryptoBalancesViewModel` initializes from that value and then observes the same persisted preference.
- `summarizeCryptoBalances` is shared by the collapsed carousel and expanded exchange header, so duplicate asset snapshots produce the same per-asset balance and stable asset-scoped keys at both endpoints.
- `SharedCardKeys.exchange*` includes the source namespace and canonical exchange code; balance keys also include the asset symbol. This avoids duplicate exchange keys while Home and the crypto overview coexist during a NavHost transition.

## Motion, themes, and previews

`SharedCardTransition.kt` contains the reusable namespaced keys, spring-driven bounds and logo helpers, overlay clipping, and the detail-card corner-radius morph. Expanded detail surfaces use Material color-scheme colors, while existing collapsed bank/exchange branding remains intact; official artwork is passed through unchanged. Back navigation uses the same keys in reverse. Stable pager keys and identity-scoped endpoints avoid stale or colliding elements during horizontal swipes.

Collapsed/expanded light/dark previews are in `BankDetailScreen.kt` (provider card), `CryptoBalancesScreen.kt` (exchange card), and `AccountDeckFanOut.kt` (Home pager/list modes). Preview controls and fan-out accessibility labels use localized string resources.
