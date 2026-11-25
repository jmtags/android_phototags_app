# Epson L3210 / L121 direct USB print recovery

This fix is limited to the L3210 and L121 USB profiles used by Photobooth,
ID Photo, saved-photo reprints and the corresponding Admin picture tests.

## Problems corrected

- The L121 TIFF/PackBits encoder could emit a 129-byte literal packet. The
  format allows at most 128 literals per packet; its invalid header could
  desynchronize the printer's compressed raster stream.
- The L3210 shared the L18050-specific JPEG/custom-page workaround. It now has a
  dedicated standard ESC/P-R RGB 4R profile, matching the protocol used
  by Epson's L3210 vendor driver. Fast/Balanced retain 360-DPI input; High uses
  the vendor's 720-DPI input resolution and corresponding page dimensions.
  Admin tests and production modes use that same
  profile. It does not retry an uncertain job in a different protocol.
- Blocking device-ID, status and bulk-response checks ran on the main thread
  before the print worker started. An unresponsive USB printer could hold the
  interface for several seconds before any print bytes were sent. Target image
  jobs now perform those checks in their worker using the captured connection.
- L121 print failures used the ESC/P-R end/reset sequence even though L121 uses
  ESC/P2. Its failure recovery now uses an ESC/P2-specific sequence.
- The target profiles could accept the only attached Epson regardless of model,
  and could fall back to an unrelated bulk interface. They now require their
  known model identity and a printer-class bulk OUT endpoint for image jobs.
- Target sends, resets and recovery retain the connection that opened the job.
  Replacing that connection stops the target job instead of sending its bytes
  or recovery commands to a newly selected device.

The L121's existing model-80 ESC/P2 raster settings are retained. L18050 keeps
its existing JPEG/custom-page output. Canon, thermal printer and camera code
paths retain their existing behavior. The L3210 reference is Epson's
[202101w Linux driver source package](https://download3.ebz.epson.net/dsc/f/03/00/15/15/02/f5cba2761f2f501363cdbf7e1b9b9879b0715aa5/epson-inkjet-printer-202101w-1.0.2-1.src.rpm),
whose supported-printer list includes L3210 and whose library uses ESCPR mode.

## Validation

Run `:app:testDebugUnitTest :app:assembleDebug`. Regression tests independently
decode L121 compression at packet boundaries and across nozzle bands, parse
L3210 job/page/media/RGB row framing, and exercise target model matching,
endpoint/worker policy and L121 recovery bytes.
Review the shared-file diff against the saved pre-change baseline and compare
hashes of all other printer and camera source files.

Initial recovery validation passed: debug APK build and 140 unit tests, including
15 new Epson regression tests. Of the 38 pre-existing Kotlin source files,
35 match their pre-change hashes; the three shared-file diffs are limited to
the targeted dispatch, encoding and transport branches described above.

No Android device or printer was attached during implementation. A successful
build or USB send does not establish that a physical page printed. Validate on
each actual printer with this ladder:

1. Select its exact model, connect through USB OTG and run the safe Admin probe.
   Check the model, IEEE 1284 command list and printer-class OUT endpoint.
2. Run its small Admin picture test with the correct paper loaded.
3. Print one decorated Photobooth session, then one ID Photo sheet.
4. Repeat a session and a saved-photo reprint. If a send failed, confirm recovery
   before submitting another job; do not automatically reprint an uncertain job.

For unresolved field reports, capture the printer log, selected paper/media,
Android model/version and whether the device did nothing, stopped partway or
printed garbled output. Hardware failures, unsupported paper and printer error
states still need their actual diagnostic results.

## L3210 centering and High quality follow-up (2026-11-23)

The earlier L3210 implementation enlarged the final 1116 x 1696 layout to cover
1440 x 2160 paper, cropping the template and enlarging ID portraits. Its separate
page-placement helper now fits the complete composition into its intended
268 x 408 point footprint and centers it. Saved photos decoded at a different
pixel size retain that footprint. The L3210 wrapper rotates landscape saved
photos into the same portrait feed orientation as fresh prints. Explicit X/Y calibration offsets are retained;
use zero offsets when checking centering. White margins already present in the
composition remain white even when borderless printing is selected.

Epson's official 202101w `TableColorMediaTypeQuality` maps Premium Glossy High
to resource 13; `TableResourceParameter` specifies 720 x 720 input for that
resource. High now uses 2880 x 4320 dots and `setj` input-resolution code 1,
instead of 1440 x 2160 with code 0. RGB input is rendered in 32-row bands to
avoid allocating a full 720-DPI ARGB bitmap. The full RGB USB job is still
buffered in one exact-sized array without a second full-job copy, so High
transfers about four times as much raster data as Balanced.

The RGB profile no longer sends the JPEG-style five-byte `j/sets` packet.
Bordered 4R uses the vendor's 42-dot margins at 360 DPI (84 at 720 DPI). The
`setj` origin includes these margins once; `dsnd` row positions are relative
to that origin. L18050, L121, Canon, thermal and camera implementations retain
their existing paths.

Regression coverage checks complete High-quality row counts and termination,
resolution and geometry consistency, bordered origins, RGB bytes, centered
layout bounds, physical ID size and resized reprints. Hardware validation is
still required: with 4R paper and zero offsets, print both a new Photobooth page
and a saved reprint at Balanced and High, then an ID sheet; check bordered and
borderless output separately.

Final follow-up validation passed: `:app:testDebugUnitTest :app:assembleDebug`,
152 tests with zero failures/errors, and APK signature verification. The
packaged DEX contains the new placement helper, exact buffer class and L3210 v2
driver marker. The 37 other existing source files match the follow-up baseline;
shared-file changes are limited to the L3210 generator, its Admin hint and its
log marker. No printer or Android device was connected for physical testing.

Test APK: `PhotoTags-0.2.102-l3210-centering-high-debug.apk` (version 0.2.102,
code 113). SHA-256:
`E4575A746E843FEA954CE1C98FFD634C3B371DD4F81DB0E259C0C444AD46F283`.
