# Prop-firm logo assets

Prop-firm artwork is shown only to identify a firm associated with a user's local records. Any mark remains the property of its respective owner. GebetaBirr is independent and is not affiliated with, sponsored by, or endorsed by any firm listed in the registry. The app does not imply that a user's records or results are verified by a firm.

## Bundled firm logos

There are currently **no bundled third-party prop-firm logos**. Every registry entry has a null `logoResId`, so `GebetaPropFirmLogo` renders its localized monogram fallback. This is intentional: a public website, search result, aggregator listing, or downloadable press kit alone is not proof that a particular file may be redistributed in an app.

| Firm | Android asset | Source / format | Usage permission | Trademark ownership |
| --- | --- | --- | --- | --- |
| None | — | — | No firm-specific logo asset has cleared both asset-level provenance and app redistribution review. | — |

## Reviewed but not bundled

| Candidate | Provenance / format | Review outcome |
| --- | --- | --- |
| FundedNext | Candidate downloaded from [Brandfetch — fundednext.com](https://brandfetch.com/fundednext.com); PNG, 180 × 180 px, RGBA. | **Not bundled.** FundedNext's [official press page](https://fundednext.com/press) says media-kit logos and brand assets are free to use with attribution and must not be altered. That statement does not verify that this particular Brandfetch-hosted PNG is the current, unaltered media-kit asset. Its exact provenance and applicability of the permission remain unverified. The candidate has been removed from Android resources. FundedNext is identified as a GrowthNext F.Z.E. brand/trademark on the [official FundedNext site](https://fundednext.com/). |

## Other registered firms

All other registry entries use the localized monogram fallback. Do not copy a logo from a search result, Brandfetch, another aggregator, or a source repository unless the exact asset and applicable redistribution permission are established. Several firms' terms expressly restrict unauthorized use of marks or site materials; no permission has been inferred from the availability of a press kit.

Keep distinct brands and domains distinct unless the relationship is verified. In particular, Alpha Trader and Alpha Funded remain separate registrations; FundingPips Ultra and Funded Pips do not inherit FundingPips' mark; and Goat Funded Trader is not a substitute for GFT Funding.

## Adding an asset

Before adding a `logoResId`, verify the exact current asset and the right to bundle it in GebetaBirr. Update this file with the first-party or clearly licensed source URL, original format and any conversion, the applicable use terms and required attribution, and the trademark owner. If any of those are unclear, leave `logoResId` null.
