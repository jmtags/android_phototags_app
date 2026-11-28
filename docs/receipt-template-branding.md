# Receipt Booth template branding

PhotoTags 0.2.116 (127) adds **Admin > Branding > Use business name on receipt templates**.

Enter the company name in **Business name**, enable the switch, and press the existing Admin **Save** button. Cancel/discard restores the previous switch value along with the other branding settings. The switch is off by default, including for existing installations. An empty or whitespace-only business name keeps the original labels even when the switch is on.

The switch replaces PhotoTags in all 22 brand labels and credits across the 12 built-in Receipt Booth designs. For example, `PHOTOTAGS PIRATE CREW` becomes `ACME STUDIO PIRATE CREW`, and `The PhotoTags Times` becomes `The Acme Studio Times`. Other titles, wording, photos, decorations, and template geometry remain in place. Imported background images are not rewritten.

Replacement labels use the template editor's existing condensed sans, serif, or monospaced style. The original decorative lettering is baked into raster artwork rather than supplied as reusable font files. Text shrinks to fit its reserved area and is clipped to that area, so long company names cannot cover photos or neighboring content. Short names remain clearest on thermal paper.

Customer template thumbnails, the Admin built-in-template picker/editor, customer preview, print, saved/download image, and animated GIF use the same replacement rules. Print/export requests capture the resolved company name once, so later Admin changes cannot alter an already captured request. Changes to printers, transport, image filters, payment, cameras, and unrelated booth modes are outside this feature.

Existing Admin template text overrides are retained. An override without the word PhotoTags, including an explicit blank, is left as written. If an override still contains PhotoTags, only that word is replaced for output; the saved override is not rewritten. Turning the switch off restores the previous wording.

## Implementation

- `MainActivity.kt`: branding switch, preference persistence, Admin settings snapshots, immutable print/export branding value, template thumbnails and rendering.
- `ReceiptTemplateBranding.kt`: local name resolution, literal/case-aware replacement, and per-template label bounds/styles.
- From 0.2.117, name resolution and literal replacement delegate to `TemplateBrandingText.kt`, shared with Newspaper Booth. Receipt rendering and its independent switch are unchanged.
- `ReceiptTemplateBrandingTest.kt`: default/blank behavior, credits, manual overrides, literal punctuation/Unicode/long names, and coverage/photo separation for every built-in design.

## Device acceptance check

Enter a short company name, enable the switch, Save, restart the app, and inspect all 12 Receipt Booth designs. Repeat with the switch off and with a blank business name. Test a long name, punctuation, an Admin-locked built-in template, a manual text override, and an imported background. Add photos, stickers, and a signature, then compare the preview, physical receipt, downloaded image, and GIF. Check that decorative lines around the small publisher labels remain visible. Physical device and thermal-print checks remain required.


## Completed software validation

The final `testDebugUnitTest` and `assembleDebug` run passed: **209 tests, zero failures/errors/skips**. The APK reports `com.phototags`, version 0.2.116 (127), and passes ZIP-integrity and Android v2-signature verification. Its signing certificate matches the previous APK. Final source hashes remained unchanged throughout the build.

Source comparison confirmed that the existing capture flow, booth editor layouts, image filtering, photo-placement drawing, printer implementations, payment code, and Newspaper Booth zodiac flow remain unchanged. No bundled template image assets were modified. No Android device was connected, so physical UI/printing checks have not been performed.
