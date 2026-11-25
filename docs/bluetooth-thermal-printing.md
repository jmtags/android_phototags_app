# Bluetooth thermal printing

PhotoTags 0.2.70 adds Bluetooth Classic serial (SPP) output for thermal ESC/POS
printers. The VOZY G80 uses the existing 80mm / 576-dot image profile. Bluetooth
printing has been confirmed by the user on the G80. BLE-only interfaces are not
supported by this connection method.

## Quality mode (0.2.71)

Under **Admin > Print > Thermal Connection > Bluetooth**, select **Quality
(slower)** and save. This is the default after upgrading, including existing
Bluetooth installations. **Fast** retains the original 0.2.70 transfer timing.

Both modes send the same full-width ESC/POS image bytes. Quality uses 256-byte
chunks with 30 ms pauses and adds an 80 ms pause after each complete image band
and its line feed. Fast uses 512-byte chunks with 15 ms pauses. Quality also
waits 1 second after sending before closing the socket (Fast: 300 ms).

This targets possible receive-buffer or processing timing differences on the
printer's Bluetooth interface. The cause of the USB/Bluetooth quality difference
has not yet been confirmed, and slower transfer cannot increase the printer's
physical resolution or guarantee a darker print.

The test pattern includes gray shades and fine lines. Compare the same saved
photo on the same printer and paper through USB, Bluetooth Quality, and Bluetooth
Fast. Check for missing bands, lighter areas, and lost details. The mode applies
to normal thermal photo jobs, receipt copies, saved-photo reprints, voucher slips,
and the Bluetooth test. Save/Cancel and in-flight print settings include this mode.

Band boundaries follow the length fields in the
[ESC * command](https://download4.epson.biz/sec_pubs/pos/reference_en/escpos/esc_asterisk.html).
Binary pixel data is skipped as a complete payload when locating boundaries.

## Setup

1. Turn on the printer and enable its Bluetooth mode.
2. Pair it in the Android device's Bluetooth settings. Use the printer's own
   instructions or self-test slip for its Bluetooth name and pairing PIN.
3. In PhotoTags, open Admin > Print and choose **VOZY G80 / ESC/POS 80mm**.
4. Under **Thermal Connection**, choose **Bluetooth**, then **Select Bluetooth
   printer**. Allow Nearby devices permission if Android asks.
5. Select the paired printer by its name and address. Other paired Bluetooth
   devices may be listed, so select the printer rather than PhotoTags-Coin.
6. Tap **Print Bluetooth test**. Check that both text and the complete border
   and circle print correctly.
7. Save Admin settings. Print a normal receipt, a multi-copy receipt, a saved
   photo, and voucher slips as needed to verify the workflows you use.

Quick Setup also exposes the thermal connection options. USB remains the
default for existing installations. Select **USB cable** to return to USB.

## Troubleshooting and verification

- A successful send means Android sent the bytes; it does not confirm paper
  output, paper availability, or completion at the printer.
- If the printer is absent, pair it in Android settings and reopen the picker.
  BLE-only devices are excluded. Close any other app using the printer.
- Printer Tools displays connection and send errors. A failed job is never
  retried automatically: inspect any partial output before manually retrying.
- The connection has a 20-second timeout and each write has a 30-second timeout.
  Data is sent in paced chunks according to the selected quality mode. Only one
  Bluetooth job sends at a time.
- Printer Bluetooth settings are independent of the Bluetooth coin reader.
  Test simultaneous use on the target Android device if both are needed.
- For hardware acceptance, also test Bluetooth disabled, permission denied,
  printer off/out of range, and returning to USB mode.
