G80 USB photo parity - PhotoTags 0.2.92 (103)

The user confirmed G80 Bluetooth photo output from 0.2.91 is now correct. USB
still called the generic ThermalEscPosJob and therefore did not receive the same
gamma correction, dithering or full-height raster encoding.

G80 USB now calls the exact same G80PhotoImageJob as Bluetooth, using the same
saved G80PhotoTone. No working Bluetooth encoder, transport or preference values
were changed. Session printing, saved-photo reprinting and the 80mm Admin image
test all route through the same image preparation helper.

The existing USB thermal-device selection is retained. If that selected device's
manufacturer/product descriptors identify G80, its 576-dot jobs automatically use
the G80 encoder. Generic POS descriptors need an explicit opt-in under Admin >
Printer > USB cable > Use VOZY G80 photo settings. This switch applies to that
USB model's vendor/product IDs and descriptor strings. It does not silently
assign G80 behavior to every 80mm printer or infer USB identity from Bluetooth
pairing. Identical generic descriptors/IDs share the manual model override;
the switch is a model binding, not a serial-number-specific physical-device binding.

G80 PHOTO LIGHTNESS is available on USB when the profile is enabled, and uses the
existing Bluetooth setting rather than an independent USB value. The options and
their stored names/gamma values remain unchanged. USB users may explicitly turn
the profile off to return to the prior generic encoding.

Other USB devices and 384-dot jobs retain the previous converter/threshold. USB
discovery, endpoints, sending, queues and permission handling are unchanged.
Bluetooth generation/delivery and all camera code are unchanged. No firmware
density or speed commands are added.

ThermalUsbPhotoIdentityTest covers exact model detection, generic-model opt-in,
per-model preference isolation, explicit opt-out, similar model numbers,
descriptor normalization and exclusion of 384-dot jobs. Existing G80 raster and
Bluetooth tests continue to validate their shared working path. Source-baseline
diff review verifies that existing USB send methods were not modified.

Physical acceptance: compare the same saved receipt over G80 Bluetooth and USB
with the same G80 PHOTO LIGHTNESS selected. If the USB product name is generic,
enable the model switch once. Check a session print, a gallery reprint, and the
80mm Admin image test. This release reuses the user-confirmed Bluetooth encoder;
USB physical tone equality still requires checking on the printer.

Validation result: Android build succeeded; all 92 JVM tests passed. APK version
0.2.92 (103) and ZIP integrity verified. Physical USB comparison remains pending.
