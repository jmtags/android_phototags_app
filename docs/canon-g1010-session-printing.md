# Canon G1010 session printing — 0.2.84 (95)

## Photo profile correction

The user confirmed that the Admin Canon test prints, while Rush ID and
Photobooth do not. The Admin test uses 300 dpi plain-paper monochrome. Sessions
default to color, glossy paper and Balanced Photo; that previously selected
300 dpi CMY with two-bit photo ink settings. Fast Photo also used a 300 dpi
plain-paper ink mode with photo media codes.

The G1000 reference driver lists photo-paper modes at 600 dpi. Photo Fast and
Balanced now select its normal 600 dpi CMY/four-level mode (quality 2); High
selects its 600 dpi high mode (quality 3). Fast and Balanced therefore share
the supported normal mode on the G1010. Plain color and monochrome retain
their existing 300 dpi profiles. Saved settings require no manual changes.

Reference checked against the local Gutenprint source at
`C:/tools/gutenprint-source/src/main/canon-modes.h` (`canon_PIXMA_G1000_modes`),
`canon-media-mode.h` (`canon_PIXMA_G1000_modeuses_PP`), and `canon-inks.h`
(`canon_7_C4M4Y4_inkset`). The upstream driver is maintained in
[Gutenprint](https://github.com/echiu64/gutenprint/tree/master/src/main).

Production image jobs and protocol tests share the setup builder. Six new
regression tests check supported photo modes across paper sizes/media, Fast
and High modes, unchanged plain/monochrome modes, and rejection of the old
unsupported profile. These validate generated command bytes, not physical output.

Session JPEG export/gallery failures no longer abort printing or invoke print
failure recovery. Print preparation and Canon submission details are recorded
in App Debug Logs to distinguish composition/export problems from USB failures.

## USB handling (0.2.83)

Rush ID and Photobooth both submit Canon raster jobs through UsbPrinterManager.
Canon opening previously performed blocking USB control transfers on the main
thread, including when invoked by the permission broadcast receiver. Opening and
image printing now use one background executor. Permission requests remain with
Android's existing USB permission flow.

The Canon worker now reports connection/open/claim exceptions and releases its
queue state after an exception. A failed send stops the queued batch rather than
starting another job against a failed connection. A subsequent request can open
the printer again. These errors reach the same session recovery/status handling
as other printer failures.

Canon photo writes now allow 60 seconds per chunk (previously 10 seconds) for
raster backpressure. A failed transfer is not retried, because an ambiguous USB
timeout may already have delivered part of the data. Epson/thermal write timing,
Canon raster format and the user's paper/media/quality settings are unchanged.

Physical verification requires a connected G1010 and Android device: print a
Rush ID sheet and Photobooth layout, repeat after first-time USB permission,
then disconnect/reconnect to check recovery. Build/unit tests cannot establish
that the reported hardware failure is resolved. No device log or connected
printer was available during this change.
