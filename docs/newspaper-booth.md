# Newspaper Booth

Version 0.2.104 (115) adds Newspaper Booth as a fourth customer mode.

Version 0.2.108 (119) connects Newspaper Booth to coin, voucher and native QR Ph
payments after template/frame selection and before capture. Its independent A4
price is saved in Admin > Payments and Newspaper Quick Setup, defaults to PHP
150.00, and covers one A4 page for any 1–4 shot count. One voucher print credit
covers one page. Existing licensing/trial and free-session rules still apply.

Validation for 0.2.108: all 179 Android unit tests and both final Gradle tasks
(`:app:testDebugUnitTest :app:assembleDebug`) passed. APK manifest and v2 signature
were verified. All 85 website tests and its production build passed, including
real local SQL checks and repeatable migration/reporting tests. Only
`MainActivity.kt` and `payments/QrPaymentCore.kt` changed among existing Android
application source files; camera and printer driver hashes match the baseline.
No Android device was connected, and no live payment or physical print was tested.
Website source is pushed as `b655501` on `main`; the live database migration and
production rollout remain separate steps. The installable local debug APK is
`PhotoTags-0.2.108-newspaper-payments-debug.apk` (86,564,347 bytes), SHA-256
`547C1ED982F0CCA120CD5EF4E5A891F0167A104CDEBEDB69503E48E060264B38`.

Version 0.2.107 (118) rebuilds all four designs as full A4 pages and gives every
template 1-4 shots. The PhotoTags Times, Wanted, and The Everyday Icon reuse their
original masthead lettering in new page-wide layouts. Daily Moment is rebuilt in
its newspaper style. Each page has themed captions, editorial copy, columns,
folios and a small ruled signature/note area. One-shot pages fill the remaining
column with theme-specific stories instead of leaving an empty white rail.

Customers choose a template and shot count before capture. Admin Quick Setup sets
the saved starting design; it is restored after restart and participates in
Admin save/cancel snapshots. The selected design and count are captured with the
print request and drive photo positioning, previews, printing and QR downloads.

The new layouts fill the A4 canvas without stretching source artwork or faces.
Small content/printing margins remain to protect page borders. Earlier versions
centered the narrow artwork with large side margins; that behavior is replaced.

## Setup

1. In Admin > Session > Customer Mode Menu, enable **Newspaper Booth**.
   Upgrades preserve the previously saved menu, so the new choice starts hidden
   when a saved menu already exists. Fresh installations offer all four modes.
2. Under Configure Mode, select **Newspaper Booth**. Starting in version 0.2.105
   (116), this opens its four-step **Quick Setup** wizard:
   - **Camera:** shared camera source and countdown.
   - **Printer:** A4 inkjet printer and color / black-and-white output.
   - **Template and Retry:** Template choices, retake limit and cute-icon groups.
   - **Payment and Session:** A4 price, shared coin/voucher switches, QR Ph setup
     information, Start-menu visibility and downloads.
   Changes save automatically, including on Exit, as with the other mode wizards.
   Camera settings and icon groups remain shared with other modes. Printer/color
   and retake settings are saved in Newspaper Booth's own output profile.
3. Load A4 bond paper and use **Print A4 Newspaper Test** before a customer session.
   This button remains available in **Admin > Print**.

Newspaper has its own saved output profile. Paper is fixed to A4 portrait, plain
paper, balanced quality and bordered output. Thermal printers are excluded from
its Print panel, and capture/printing rejects a thermal selection. Camera source,
camera countdown, kiosk orientation and icon-group visibility remain shared.
Newspaper has its own payment price and uses the existing payment methods. Setting
its price to zero or disabling payment methods permits free sessions under the
existing licensing/trial rules. QR Ph requires the website server update and
`supabase/migrations/202611250001_newspaper_booth_payments.sql` from the website
project; it extends accepted payment/transaction modes and business reporting.

## Customer flow

Start > Newspaper Booth > choose a template and 1–4 frames > payment when enabled > automatic photo countdown/captures >
signature and cute icons > Print Newspaper > download QR.

All designs have dedicated layouts for one, two, three and four unique photos.
One photo is paired with an editorial rail; two photos use portrait columns;
three use a large feature photo and two supporting shots; four use a captioned
two-by-two grid. Customers can reposition and zoom each photo. Retakes use the
configured limit, and signatures/icons appear in print and digital copies.

The page text and geometry are rendered at A4 print resolution instead of
stretching a narrow bitmap. The original PNGs remain bundled for provenance and
masthead lettering. The theme renderer adds dates, appropriate headlines, copy,
photo captions, case-file or cover details, and signature rules dynamically.

The complete design is fitted inside the printer's image area to preserve the
outer newspaper border. The download is a 2480 × 3508 JPEG of the composed page,
also saved in Pictures/PhotoTags using the existing local-save workflow.
Newspaper QR upload is enabled independently of the Photobooth download switch.
The existing download service requires internet; an upload failure does not stop
local printing or saving. No GIF is generated for this mode.

## Printer isolation

- Canon G1010 uses its existing direct A4/plain-paper raster encoder.
- Epson L121 uses its existing L120-model ESC/P2 encoder with A4/plain paper.
- Epson L3210 uses a new A4/plain-paper 360-DPI RGB ESC/P-R encoder.
- Epson L18050 uses a new A4/plain-paper 360-DPI JPEG ESC/P-R encoder.

The two new ESC/P-R profiles specify A4 dimensions, 3 mm margins and normal
plain-paper quality. They are dispatched only for Newspaper Booth, including its
Admin test and saved-photo reprints. Existing 4R, thermal and camera driver sources
and transport implementations are unchanged. The [ESC/P-R protocol research](https://github.com/ezrec/python-epson/blob/master/epson/escpr.py)
documents the custom-page and JPEG framing used to inform the new A4 profile.

## Validation

Run `:app:testDebugUnitTest :app:assembleDebug`. Coverage includes all frame counts,
photo-slot alignment against the actual PNG, menu migration, complete RGB A4 rows,
plain-paper media, bordered geometry, JPEG chunk preservation and job endings.
Existing device/profile tests remain in the suite.

Device validation is still required for portrait/landscape UI, each camera source,
retakes, signing/icon placement, local saving, online/offline download behavior,
and physical A4 output on each configured printer. No Android device or printer
was connected during development; unit tests do not establish physical output.

## Completed local checks

The debug build and all **171 unit tests** passed (0 failed, 0 skipped).
APK signature, package, version 0.2.104 / code 115, template inclusion and final
Newspaper classes were verified. All 42 existing application source files outside
MainActivity.kt and KioskMode.kt match the saved baseline. The old production
printer dispatcher and Receiptbooth editor were also compared against that
baseline; their existing branches are preserved.

APK: `PhotoTags-0.2.104-newspaper-booth-debug.apk`.
Size: 82,476,406 bytes.
SHA-256: `9855FA3AB5F46901A87AE077CD7E111139F21D175C0D1D73E9CEDE2A1327702C`.

### Quick Setup update — 0.2.105 (116)

The APK build and all 171 existing unit tests passed (0 failures/errors/skipped).
APK version/signature and inclusion of the Newspaper setup screens were verified.
Only MainActivity.kt changed among the 48 existing application sources; all 47
others match the saved pre-update baseline. The existing camera, printer,
payment and autosave methods were also compared and are unchanged. The new wizard
uses the existing independent printer/retake profile and shared camera/icon settings.
No Android device was connected, so opening the wizard, changing settings,
reopening it and completing a customer session still require an on-device check.

APK: `PhotoTags-0.2.105-newspaper-quick-setup-debug.apk` (82,479,482 bytes).
SHA-256: `1CB7CC9BBA7FB98A71EAC2766B545FA0317117D281B836E133AC255C2B8C411D`.

### Additional templates — 0.2.106 (117)

The APK build and all 176 tests passed (0 failures/errors/skipped). The five new
tests cover source PNG dimensions/window alignment, A4 artwork proportions,
matching editor/print coordinates, single-photo capture limits and saved template
name restoration. All four templates and the new selection/default code are in
the signed APK. The original Daily Moment renderer body matches the baseline.
Only MainActivity.kt, NewspaperComposer.kt and NewspaperLayout.kt changed among
48 existing application sources; the other 45, including every printer/camera
driver, are unchanged. The original three supplied PNGs were copied byte-for-byte.
On-device UI, composed-page appearance and physical printing remain unverified
because no Android device or printer was connected.

APK: `PhotoTags-0.2.106-newspaper-templates-debug.apk` (85,990,913 bytes).
SHA-256: `7824F18CB136799B1B8189D8CC92C7196921E96A064D602D2215D392E830F086`.

### Full A4 redesign — 0.2.107 (118)

The APK build and all 176 tests passed (0 failures/errors/skipped). Layout checks
now cover all 16 template/count combinations, full A4 content width, unique photo
indices, captions, editorial rails, paragraph wrapping, masthead crop proportions
and text/photo separation. Earlier single-photo-only tests were replaced because
every theme now supports 1-4 shots.

A host contact sheet was exported from the same page elements used by Android,
rendered in a headless browser and visually reviewed. All 16 pages rendered with
no paragraph-overflow warnings. Browser typography is a design preview, not an
Android device screenshot; actual camera/UI behavior and physical A4 printing
still require hardware testing. No device/printer was connected.

The existing capture sequence, print request/composition entry, device dispatch,
printer bitmap fitting, payment identity and all printer/camera driver sources
were compared against the baseline and remain unchanged. The page renderer and
mode wording/count choices implement this redesign.

APK: `PhotoTags-0.2.107-full-a4-newspaper-debug.apk` (86,003,273 bytes).
SHA-256: `67C414E3DCDE5C1E6E09A976C6AD910339A1EDDCC95E99E80ABE83DE56AAEE8E`.
Design contact sheet: `PhotoTags-A4-Newspaper-Layouts-0.2.107.png`.
