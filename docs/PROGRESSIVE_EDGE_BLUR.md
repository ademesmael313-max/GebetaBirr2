# Progressive edge blur wiring

`GebetaProgressiveChromeSurface` renders a reusable frosted chrome band. It uses Compose `GraphicsLayer.renderEffect` with a retained display-list copy on API 31+, where Android supports `RenderEffect`; API 24–30 use the same theme-colored gradient scrim without backdrop blur. The cached scrim reaches 0.88 alpha at the chrome edge and fades over 48.dp. Scroll progress is animated with the app's `GebetaMotionScheme`, whose effects spec snaps when the system animator duration scale is zero.

## Capture and render

1. Call `rememberGebetaProgressiveBackdrop()` in a common ancestor of the scrolling body and chrome.
2. Apply `Modifier.captureGebetaProgressiveBackdrop(backdrop)` to the scrolling content.
3. Place `GebetaProgressiveChromeSurface` after that content in draw order, pass the same backdrop, and feed `rememberGebetaProgressiveScrollProgress(listState)` through `scrollProgressState` (or use an equivalent unbounded 48.dp scroll value).

The backdrop stores display-list commands, not a per-frame bitmap. Its root position is used to align the scroll viewport with a chrome overlay in another layout slot. Capture is a no-op on API 24–30, where the chrome uses the scrim fallback.

## Screen placements

- **Home:** `AppNavGraph` owns the backdrop and receives unbounded progress from `HomeScreen`. The Home `LazyColumn` records into it. The floating navigation chrome is overlaid at the bottom of the app content instead of consuming the Home body's viewport, so the list remains available behind the glass; extra list content padding keeps the final cards reachable above the pill, and the quick-action dial is shifted above it. Other tab bars keep their prior reserved-space layout with no falloff.
- **Transactions:** the list records into a screen-local backdrop. Date headings are regular list items; once the current heading has fully scrolled away, a sibling pinned date label is drawn over the list and uses the same backdrop. Keeping that label outside the recorded `LazyColumn` avoids sampling the chrome into itself. Amount-sort mode preserves its global amount ordering and omits date grouping/pinning.
- **Account Detail:** the full-height list records behind a transparent top app bar. Top content padding reserves the app-bar's layout space while allowing scrolled rows to pass underneath it.

Date labels use the existing locale-aware `DateUtils.formatDate`; chrome adds no new visible or accessibility strings.
