# Random vouchers and offline QR payment

Starting with 0.2.109 (120), vouchers require one assigned booth mode. New batches
require mode selection and old vouchers require Admin assignment before use,
preserving their codes, balances and expiry. See [mode-specific vouchers](mode-specific-vouchers.md).

PhotoTags 0.2.100 (111) replaces the prefix/start/end voucher range with a quantity (1-300). Each code contains eight uppercase letters and numbers, generated with Java SecureRandom. O/0 and I/1 are omitted. Codes contain both character classes and are checked against active vouchers and the rest of the new batch. Generation fails without inserting a partial batch if uniqueness cannot be achieved.

Previously created vouchers remain in the same preferences JSON and retain their existing normalization, balances, expiration checks, payment records, and server transaction sync. No voucher migration or backend API change is required. Voucher codes are still local to the booth that issued them.

Voucher slips include a large, sharply rasterized QR plus the readable code. The QR contains exactly the voucher code; it is not an online URL and it does not grant payment without the normal local balance and expiry checks. Symbols have a four-module quiet zone and medium error correction. The QR is 352 dots square on the 384-dot printer profile and 384 dots square on the 576-dot profile, centered within the existing print width. The voucher job uses ESC * 24-dot bands already used by PhotoTags thermal printers. Photo tone processing and dithering are not applied to QR modules. Existing printer drivers, routing, feed, and cut behavior remain unchanged.

Voucher payment opens Scan QR by default. Type code provides manual entry, including for existing vouchers. A dedicated payment-only CameraX Preview/ImageAnalysis view initially prefers the device rear camera with front fallback and a Switch camera control; the scanner remembers its own camera choice. It does not change the selected photo capture camera. Camera permission denial or absence leaves Type code available. Permission requests are separate from the photo capture permission callback. QR decoding uses bundled ML Kit barcode scanning with ZXing as a fallback and works offline without downloading a model or calling a server.

The analyzer keeps only the latest frame, runs off the UI thread, and closes every ImageProxy. It handles Y-plane row padding, pixel stride, and buffer offsets. A presentation gate suppresses repeated submissions while the same QR remains visible; removing it for at least 1.2 seconds permits a retry. Main-thread payment state checks reject callbacks after leaving voucher payment. Detaching the scanner clears its analyzer, unbinds only its own two use cases, invalidates pending callbacks, and shuts down its worker. CameraX lifecycle binding stops camera streaming in the background. The scanner does not invoke unbindAll or any UVC/Canon controller.

## Validation

Android debug build passed. All 120 application unit tests passed with no failures or skips, including 15 voucher tests.

Unit tests cover code length, mixed character classes, full batch uniqueness, collisions against existing and newly generated codes, exhaustion without partial results, legacy normalization, exact code recovery from the actual printed ESC * payload for both widths, Unicode/legacy QR payloads, all four rotations, inversion, camera stride/offset handling, empty frames, truncated buffers, both Bluetooth pacing settings, and duplicate scan suppression/retry.

Baseline comparison verifies unchanged USB/Bluetooth printer managers, UVC and Canon controllers, photo camera binding functions, stopCameraSession, shared print dispatch, transaction completion/accounting, and voucher expiry functions. The bundled ML Kit barcode-scanning dependency is used only by the voucher scanner. Existing shared ML Kit common/vision versions remain unchanged.

Device checks remain necessary: create and print vouchers through the selected printer; scan the paper using front/rear cameras; deny/grant permission; type an existing voucher; try expired, unknown, depleted, and insufficient vouchers; hold one QR in view and check exactly one deduction; remove/retry an invalid code; switch payment methods, cancel, rotate, background/resume, and continue into normal photo capture. Check the print counter and payment transaction after successful redemption.

## References

- [Android CameraX image analysis](https://developer.android.com/media/camera/camerax/analyze)
- [ZXing luminance source](https://github.com/zxing/zxing/blob/master/core/src/main/java/com/google/zxing/PlanarYUVLuminanceSource.java)
- [Epson ESC * bit-image command](https://download4.epson.biz/sec_pubs/pos/reference_en/escpos/esc_asterisk.html)
- [Java SecureRandom](https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/security/SecureRandom.html)

## Scanner reliability update: 0.2.101 (112)

The scanner now requests approximately 1280x720 analysis frames, with CameraX resolution fallback for device support, and passes image rotation to the bundled ML Kit QR-only detector. This statically bundled barcode model is available offline immediately after installation. ZXing remains an independent fallback. The QR printing bytes, existing vouchers, redemption checks, manual entry, transaction records, photo capture functions, and printer drivers are unchanged.

The scanner initially prefers the rear camera (with front fallback), remembers only its own front/rear choice, and offers periodic center focus/exposure metering, tap to focus, and a bounded zoom control when the camera supports it. These controls do not change the configured photo capture camera.

A pre-fix Java reproduction (scripts/VoucherCameraFixtures.java) showed that the 0.2.100 decoder read a 116px QR in a 640x480 high-contrast frame but missed all three faint-gray variants (110/122, 100/120, and 110/140 black/white levels). Fallback recognition now tries local and global thresholding, a central crop to reduce background clutter, and percentile contrast stretching. Regression tests cover the same faint and mirrored camera fixtures. This is a software reproduction of a recognition weakness, not proof that the user's device had the exact same cause.

ML Kit processing retains each camera frame until asynchronous detection and any fallback finish. A thread-safe frame lease releases it exactly once across completion, error, and teardown. The analyzer closes all skipped frames as well. First-frame resolution/rotation, camera selection, binding failures, and the first analysis error are logged under VOUCHER_SCAN without logging voucher values. Source comparisons verify unchanged MainActivity, both printer managers, UVC/Canon controllers, and voucher QR print bytes.

No physical Android device was connected during development. Camera focus behavior, actual printer output, and live ML Kit detection require on-device verification. The camera-frame fixtures and frame-release regression tests are automated.

Reference: [ML Kit bundled barcode scanning and input-image guidance](https://developers.google.com/ml-kit/vision/barcode-scanning/android).

Validation result for 0.2.101: Android debug build passed; all 125 unit tests passed (zero failures/errors/skips). Re-running the Java camera fixture harness against the compiled production decoder recovered all four fixtures, including the three missed by 0.2.100. APK ZIP/CRC checks passed, version metadata is 0.2.101 (112), and the copied archive matches the debug APK by SHA-256. Both ARM native barcode libraries and the bundled barcode model assets are present in the APK.
