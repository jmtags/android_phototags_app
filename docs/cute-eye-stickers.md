# Cute eye stikers — PhotoTags 0.2.80 (91)

## Replacement pack, October 25, 2026

All 30 eye/eyewear assets are replaced with the newly supplied PNGs from
`Downloads/PhotoTags_30_Cute_Eye_Stickers (1)`. Existing drawable names and the
group identifier are unchanged, preserving saved-template references and group
visibility preferences. No duplicate group or upgrade visibility reset is added.

New originals total 1,990,805 bytes. Lossless WebPs total 1,490,930 bytes, with
every decoded RGBA pixel, transparency, and original dimensions preserved.
Widths range from 276 to 302 px; heights range from 153 to 211 px. No resizing,
cropping, or additional artwork changes are applied. The largest originals are
`phototags_15_eyewear.png` (85,748 bytes), `phototags_05_eyewear.png` (81,454 bytes),
and `phototags_03_eyewear.png` (76,550 bytes). User-owned source files are untouched.

The updated `cute-eye-stickers-preview.jpg` was visually checked. APK validation
compares all 30 packaged resources byte-for-byte with the replacement WebPs.
Android assembly verifies resource compilation; no application logic changed.
On-device visual and saved-template checks remain manual.

## Initial pack, version 0.2.79

Adds all 30 supplied images under the exact requested group name,
**Cute eye stikers**. The pack contains 15 eyewear and 15 expressive-eye images.
It is included in Receiptbooth and Photobooth, portrait and landscape sticker
palettes, Admin template editors, and Admin/Quick Setup group visibility lists.
The group is enabled once on upgrade and can subsequently be hidden normally.
Previously hidden groups retain their selections.

The original Downloads files are untouched. Android drawable-nodpi resources
use the `sticker_cute_eye_` prefix. PNGs total 2,099,780 bytes; lossless WebPs
total 1,591,994 bytes. Source dimensions (262/263 by 199/200 pixels), alpha,
and every decoded RGBA pixel are preserved; no upscaling, cropping, or artwork
cleanup was applied. Some source images contain cropped edges or fragments
from neighboring artwork; those remain as supplied. Large enlargement is
limited by the source resolution. A contact sheet was visually checked in
`cute-eye-stickers-preview.jpg`.

Largest originals: `phototags_15_eyewear.png` (88,690 bytes),
`phototags_10_eyewear.png` (85,293 bytes), and `phototags_07_eyewear.png`
(84,863 bytes).

Manual device checks: verify all 30 stickers in both modes and orientations,
resize/rotate/place them, check preview and printed/digital output, save and
reload an Admin template, and hide/re-show the group across app restarts.

## Pending Receiptbooth printer recovery fix

This version also completes the earlier disconnected-printer request. Receipt
print errors during a session go to the existing completion/download screen
without reopening capture or print steps, including when Bluetooth submission
fails. Missing USB thermal/Epson messages invoke recovery. Bluetooth session
failures do not overlay a diagnostic dialog on the customer's QR screen.
The completion text reports print unavailability when failure is detected
before opening it. Failed paid-print fulfillment remains available for review
in the existing journal, rather than being recorded as a successful print.

The QR upload setting and network service must be enabled/available to deliver
a digital copy. The image upload continues independently of printer recovery.
Five regression tests cover disconnected Bluetooth, missing USB, preparation
failure, unrelated diagnostics, and other booth recovery behavior.

No connected Android device is available to reproduce the reported app closing
or verify physical printing. Device checks still required: finish a Receiptbooth
session with no USB printer, with Bluetooth printer off/unpaired, and with a
working printer; verify the download QR and the saved photo in each case.
