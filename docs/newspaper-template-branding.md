# Newspaper Booth template branding

PhotoTags 0.2.117 (128) adds **Admin > Branding > Use business name on newspaper templates**. Enter the company name in **Business name**, enable the switch, and press the existing Admin **Save** button. The setting participates in Save/Cancel and persists across restarts.

The switch is independent of Receipt Booth branding and defaults off. An empty or whitespace-only business name keeps the original newspaper design.

All four built-in designs use the company name for their PhotoTags labels and footer credits:

- **Daily Moment:** replaces the PhotoTags footer credit; its Daily Moment title remains.
- **Front Page:** uses `The Acme Studio Times` for a company named Acme Studio, with the corresponding footer name and credit.
- **Wanted:** uses `ACME STUDIO SHERIFF'S OFFICE` and the company footer credit; the WANTED artwork remains.
- **Everyday Icon:** replaces the PHOTOTAGS cover masthead with the company name and changes the footer credit.

Newspaper text keeps its existing serif/sans styles and shrinks to its reserved width. The Front Page and Everyday Icon PhotoTags mastheads were raster crops; when branding is enabled, they are replaced with editable bold-serif text inside the same reserved masthead area. Exact decorative lettering baked into those images is not a reusable font. When branding is disabled, their original image mastheads return unchanged.

The same page elements drive Admin/customer template thumbnails, Step 1 samples, Step 2 captured-photo previews, Admin A4 tests, print, local save, and downloaded images. Print requests and Admin tests capture the resolved company name before background work, preventing later settings changes from changing an already captured job. Branding remains local and requires no internet connection.

Photo frames, 1–4-shot layouts, captions, zodiac content/artwork, signatures, cute icons, color controls, payments, cameras, and printer implementations are preserved. Receipt Booth's existing replacement rules are shared through `TemplateBrandingText.kt`; its rendering behavior is unchanged.

## Implementation and checks

- `MainActivity.kt`: separate toggle/preference, settings snapshots, preview/sample calls, and immutable print branding.
- `NewspaperPageDesign.kt` / `NewspaperComposer.kt`: optional branding over the existing page-element pipeline.
- `TemplateBrandingText.kt`: shared literal, case-aware company-name replacement.
- `NewspaperBrandingTest.kt`: disabled/blank compatibility, all 208 template/count/reading combinations, unchanged geometry/content, long names/punctuation, and branded host previews.
- `NewspaperDesignPreview.kt`: optional branded previews under `app/build/reports/newspaper/a4-layouts-branded.html` and `zodiac-goat-branded.html`.

## Device acceptance check

Enable only Newspaper branding, Save, restart, and check all four templates with 1–4 photos and both a zodiac reading and Skip. Confirm Receipt Booth follows its own switch. Repeat with a blank name, a long name, punctuation, both color settings, and branding off. Compare the preview, physical A4 print, locally saved image, and QR download. Confirm the birthday dialog, payment flow, photos, signatures, and cute icons behave as before.


## Completed software validation

`testDebugUnitTest` and `assembleDebug` passed: **214 tests, zero failures/errors/skips**. The new tests cover all 208 combinations of template, photo count, and optional zodiac reading, plus disabled/blank compatibility, unchanged page geometry, literal long names, and branded host exports. Existing Receipt Booth tests also passed after extraction of the shared replacement helper.

The APK reports `com.phototags`, version 0.2.117 (128), and passes Android v2-signature and archive-integrity verification. Its signing certificate matches the previous APK. Source hashes remained unchanged throughout the build.

The four-photo Front Page general-text and Everyday Icon Goat-reading host renderings were visually inspected; both reported zero paragraph-overflow warnings. These are host renderings of the shared page elements, not Android device screenshots. No Android device was connected, so physical UI and A4-print checks remain pending.
