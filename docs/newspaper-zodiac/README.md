# Newspaper Booth: 2027 Chinese Zodiac Outlook

Version 0.2.115 (126). Only Newspaper Booth is affected by the custom birth-date dialog.

## Customer flow

Step 1 contains only template selection, frame count, the A4 preview, and the price when payment is enabled. It has no zodiac wording, reading panel, or birth-date/Skip buttons. Its template samples use general newspaper text.

Tapping **Start Camera** opens the optional **2027 zodiac reading** custom birth-date dialog. It shows labeled **Year**, **Month**, and **Day** dropdowns with no date preselected. Month/day choices adjust for leap years, month lengths, and today; Continue is enabled only for a complete valid date. **Continue** uses the selected birth date; **Skip** immediately selects the exact general text requested. Both proceed through the existing payment gate when required, then camera capture. Back or tapping outside the dialog cancels starting and leaves the user on Step 1.

A supported date selects one of 12 entertainment readings. Unsupported dates offer a manual animal selector or **Skip**, then continue to payment/capture. A new customer session clears the selected sign.

Step 2 contains the newspaper preview and compact photo, signature, and sticker tools. On phones the preview height follows the actual A4 bitmap ratio, with a 4 dp margin below the tools rather than a fixed 660 dp editor box. A small dropdown selects one Admin-enabled cute icon group at a time, including image and word groups. The selected group uses one horizontally scrolling strip, as in PhotoTags Light. A circular photo-tone button switches between color and black-and-white; the preview, print, saved image, and download all use that choice, including signatures and stickers. Color can be restored without changing source photos or decorations. The choice lasts only for the current newspaper session; each new session inherits the Admin photo-color setting. There is no separate zodiac prompt, description, reading panel, or birth-date/Skip controls. The sign illustration, outlook, yearly theme, lucky color, and entertainment note appear only on the composed newspaper page, including its printed, saved, and downloadable versions. The existing payment, capture, print, local-save, and download-QR flow is retained. Download uploads still require internet; this feature needs no connection.

## Offline calendar data and limits

- Civil birth dates from **January 1, 1901 through December 31, 2100** are supported by the calculation. The dropdowns accept past dates and today only; its earliest selectable year is 1800 so older dates can use the manual fallback.
- `NewspaperZodiacCalendar.kt` bundles 200 Chinese New Year boundaries. A date before its year's boundary uses the previous Chinese zodiac year, including January/February birthdays in 1901. This uses Chinese New Year, not the Li Chun solar-term convention, and requires no birth time or location.
- Boundary facts were checked against the [Hong Kong Observatory's Gregorian–Lunar conversion tables](https://www.hko.gov.hk/en/gts/time/conversion.htm) on November 25, 2026. A CSV audit copy is included here. The [2027 table](https://www.hko.gov.hk/en/gts/time/calendar/text/files/T2027e.txt) puts Chinese New Year on **February 6**, beginning the 2027 Fire Goat year.
- `scripts/refresh_newspaper_zodiac_calendar.py` is a development-only verification/generation tool. It downloads the published tables when deliberately run by a developer and extracts one date per year. It is neither packaged nor invoked by Android. All app calculations, copy, and illustrations are local.
- All 12 readings are original playful copy. Theme and lucky color are entertainment details, not certain predictions or professional advice. The printed personal reading states this explicitly.

## Privacy

The birth date exists only in the temporary dropdown dialog and its calculation callback. It is never added to a profile, preferences, saved-instance state, print request, logs, analytics, or network payload. Widget state saving, autofill, and Android content capture are disabled for the dialog and its controls; its window is protected against screen capture and its selections and adapters are cleared on dismissal. Only the animal is kept in transient session state and the immutable print snapshot. The finished newspaper intentionally includes that animal and reading in its existing print/save/download output. The birth date is absent from all output.

## Layout and implementation

- `MainActivity.kt`: Start Camera custom birth-date dialog, manual fallback, compact toolbar, enabled-group dropdown/palette, session color override, responsive editor sizing, reset, and print snapshot. The new optional editor flags default off for other booth modes.
- `NewspaperBirthDateDialog.kt` / `NewspaperBirthDateOptions.kt`: themed Year/Month/Day dropdown dialog with calendar-safe choices, no future dates, immediate Skip, and dismissal cleanup.
- `NewspaperBirthDateOptionsTest.kt`: incomplete input, month/leap-year lengths, future-date rejection, range fallback, and Chinese New Year boundary cases.
- `NewspaperEditorSizing.kt`: width-based preview height, avoiding vertical letterboxing.
- `NewspaperMonochrome.kt`: matching preview/output luminance conversion, preserving transparency and using a small strip buffer for full-resolution output.
- `ic_newspaper_group_dropdown.xml`: compact vector chevron for the group selector.
- `NewspaperEditorSizingTest.kt` / `NewspaperMonochromeTest.kt`: phone/tablet spacing regression cases and color/alpha conversion checks.
- `NewspaperZodiac.kt`: animals, original content, general copy, date-to-animal calculation.
- `NewspaperZodiacCalendar.kt`: offline boundary table.
- `NewspaperZodiacArtwork.kt` / `NewspaperZodiacDrawable.kt`: 12 original monochrome vector illustrations shared by UI, preview, and print.
- `NewspaperPageDesign.kt` / `NewspaperComposer.kt`: reserved editorial section below photos and captions, separated from signature lines; shared rendering at sample, preview, and full A4 resolutions. Paragraphs wrap and shrink to fit. All four templates retain their 1–4 photo layouts, mastheads, editorial rails, and themed keepsake lines.
- `NewspaperZodiacTest.kt`: known January/February and leap-day cases, all 200 data boundaries, range fallback, all 12 readings, general skip text, and all 208 combinations of reading/template/photo count for fit and photo separation.
- `NewspaperDesignPreview.kt`: host-generated A4 contact sheets and sign illustration sheet for visual review under `app/build/reports/newspaper`.

## Device acceptance check

On a booth device, select a January/February birthday, confirm the sign, take 1–4 shots, add a signature/sticker, and confirm preview, printed A4, saved image, and download image match. Confirm neither Step 1 nor Step 2 has zodiac controls outside the newspaper page, and that Start Camera opens the dropdown dialog before payment/capture. Test January 31 to April, February 29 to a non-leap year, the current year/month, incomplete selections, Skip, and Back. Verify the small tools-to-preview margin on narrow and wide phones. Switch between all enabled image/word groups and Signature, add and move stickers, toggle black-and-white/color, and verify the paper preview, saved image, download, and print agree. Repeat with Skip, an unsupported date and manual selection, canceled date entry, and a second customer; the new customer should inherit the Admin color setting. Do this with the network disconnected to verify the reading remains available. Physical camera/printer behavior must be checked on hardware; drivers are unchanged by this feature.

## Completed validation

`testDebugUnitTest` and `assembleDebug` passed: **199 tests, zero failures/errors/skips**. Coverage includes 200 published calendar boundaries, all 208 reading/template/photo-count combinations, responsive phone/tablet editor sizing, and monochrome color/alpha conversion. The signed APK reports `com.phototags`, version `0.2.112`, code `123`, minimum Android API 26; APK signature verification passed.

Browser rendering found no paragraph overflow in the 16 general-text and 16 Goat-reading layouts. All four personal-reading A4 designs and the general-text design were visually inspected. These are layout renderings of the same page elements, rather than Android device screenshots:

- [Daily Moment preview](preview-zodiac-goat-daily_moment.png)
- [PhotoTags Times preview](preview-zodiac-goat-front_page.png)
- [Wanted preview](preview-zodiac-goat-wanted.png)
- [Everyday Icon preview](preview-zodiac-goat-everyday_icon.png)
- [Skip/general text preview](preview-a4-layouts-everyday_icon.png)
- [All 12 animal illustrations](zodiac-signs.png)

Local verification records include APK hash, test totals, source-isolation checks, and layout results. No Android device was connected for a physical capture/print test.


## Custom birth-date dialog validation (0.2.115)

`testDebugUnitTest` and `assembleDebug` passed with **204 tests, zero failures/errors/skips**. The five added tests cover incomplete selections, leap years and month lengths, future-date rejection, the pre-1901 manual fallback, and Chinese New Year boundaries. The APK reports version 0.2.115 (126), passes archive/signature verification, and uses the same signing certificate as the earlier builds.

Source comparison against 0.2.114 confirms that MainActivity changes are confined to the Newspaper Booth date-dialog entry point, its dialog type, and the calendar import. Payment, capture, printing, other booth layouts, and offline horoscope data are unchanged. Birth-date selections are cleared when the popup closes; Skip and Continue remain visible while the fields scroll on shorter screens. No Android device was connected, so the custom popup's appearance and interactions still require a device check.
