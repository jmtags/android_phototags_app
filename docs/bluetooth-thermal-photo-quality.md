G80 Bluetooth photo tone and raster - PhotoTags 0.2.91 (102)

The user's 0.2.90 sample showed fewer regular bands after removing transfer
pauses, but its photo was too dark and still had a few horizontal breaks. USB
output on this printer was reported good. The remaining hardware cause is not
established from a photograph.

The new path runs only for a selected paired name matching G80 / VOZY G80 and
Bluetooth image printing. It operates on the final grayscale/color receipt before
1-bit conversion, leaving the digital copy and its preview untouched. Pure black
and white pixels remain exact. Midtones use host-side gamma correction, then
serpentine Floyd-Steinberg error diffusion with a neutral 127.5 threshold.

Admin Printer settings show G80 PHOTO LIGHTNESS for this paired model:
- Natural: gamma 1.0
- Lighter photos: gamma 1.5 (new default)
- Lightest photos: gamma 2.0
These are adjustable starting presets, not hardware-calibrated universal values.
They are saved in G80-only preferences. Existing Receipt Layout brightness and
contrast still affect the composed source; the G80 path does not add the generic
thermal darkness threshold on top of its tone correction.

The encoder writes one native-resolution GS v 0 image, using the image's complete
height instead of separate ESC * 24-row strips. Its only feed/cut sequence is after
the final pixel. Version 0.2.89 used GS v 0 too, but still emitted one command and
an artificial pause every24rows; this implementation does neither. Continuous
RFCOMM delivery and post-send drain from 0.2.90 are retained.

Normal session printing, saved-photo reprinting and the Admin Bluetooth image test
all use the same target-specific builder. USB passes directly to the unchanged
ThermalEscPosJob; other Bluetooth names also retain the existing builder and
threshold. Other drivers, transport timing and camera code are unchanged.
No firmware-specific heat, density, speed or memory-switch commands are sent.

Tests cover full-height command dimensions, exact binary ink/paper, gray-level
ordering, natural mean gray, reduced midtone coverage, transparency, padded width,
input limits and unchanged bytes through the continuous sender. Source baseline
comparison checks the non-target device code. A private diagnostic uses the user's
earlier digital reference outside the repository to measure dot coverage with the
actual built kernel; no user photo is bundled in the app or committed as a fixture.

Build validation: all 84 application tests passed. On the earlier supplied digital
reference (576x1383), the actual compiled kernel measured photo-area black-dot
coverage at 39.65% Natural, 30.07% Lighter and 24.16% Lightest. Pure black/white
pixel mismatches were zero. This measures software output, not printed lightness.
Private temporary diagnostic pixels/raster files were removed after the check.

Physical acceptance: install 0.2.91, confirm the paired printer is Vozy g80, and
reprint the same saved photo. The default is Lighter photos; select Lightest photos
under G80 PHOTO LIGHTNESS if dark detail still merges. Compare against USB on the
same paper. The new tone mapping cannot restore detail already clipped to black
in the digital image. Physical line elimination has not been verified without a
connected G80, and should not be claimed from passing software tests.

Primary references:
- Epson ePOS manual documents gamma brightness correction and error diffusion
  for monochrome printing; these host-side methods do not require Epson firmware.
  https://files.support.epson.com/pdf/pos/bulk/tm-i_epos_um_e_revj.pdf
- Native raster data layout and height-driven feed:
  https://download4.epson.biz/sec_pubs/pos/reference_en/escpos/gs_lv_0.html
- Established full-raster encoding and error diffusion are used by ESC/POS tools;
  this code does not assume that an upstream library proves G80 physical quality.
  https://github.com/python-escpos/python-escpos/blob/master/src/escpos/escpos.py
- Android RFCOMM blocking writes and flow control:
  https://developer.android.com/develop/connectivity/bluetooth/transfer-data
