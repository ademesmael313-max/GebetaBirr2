# Morphing status badges

`MorphingStatusBadge` is the shared Compose indicator for small idle, active/syncing, success, and error states. Material 3 is pinned to 1.2.1, which predates the `MaterialShapes` expressive API, so the badge uses `androidx.graphics:graphics-shapes:1.0.1` (`RoundedPolygon` + `Morph`) as the fallback. Its normalized morph, Compose `Path`, `MutableCubic`, and cubic-writer callback are remembered and reused during drawing; the foreground icon is composed separately and is never stretched with the outline.

## Wiring in this app

- **SMS review:** `ReviewActionStamp` maps both completed actions to `Success`, with a check for approval and a localized-color close mark for dismissal; the existing localized stamp labels remain. `SmsReviewDeckContent.finishPeel` sends `TextHandleMove` after the committed swipe/button action completes.
- **Exchange balance snapshots:** the wallet refresh action maps `isSyncing`, `refreshSummary`, and the dedicated `snapshotRefreshFailed` flag to the four badge states. The balance refresh state and its resource-backed accessibility description remain attached to the toolbar action.
- **Binance activity:** `CryptoBalancesUiState.activityRefreshFailed` records thrown and partial-source failures separately from snapshot errors. `CryptoActivityHeader` maps activity refresh, result, and error states to the badge; the active and verified states announce politely.
- **Vault unlock:** the lock seal maps PIN entry to `Idle`, an incorrect PIN to `Error`, and the verified unlock transition to `Success`. Biometric/PIN success triggers `TextHandleMove` through the badge transition.

Pass a localized `accessibilityDescription` from `strings.xml` / `values-am/strings.xml` at every call site. `GebetaMotionScheme` supplies the controlled-bounce shape motion and zero-overshoot effect/color specs. When Android animator duration scale is zero, the pulse and transitions stop and the badge draws a static state-specific shape; the vault's adjacent seal and PIN animations also snap to static values, and the lock-exit transition is removed.
