# Printing alongside download preparation — 0.2.85 (96)

Session printing now forks after composing the final print and download bitmaps.
The print worker immediately prepares the printer-specific job and submits it.
The download worker owns the separate display bitmap and performs JPEG export,
gallery saving and QR upload preparation. The print path never waits for JPEG
export, gallery storage, network requests, QR generation or the GIF future.
GIF preparation continues on its existing independent worker.

The download worker recycles its bitmap in a finally block. The print worker
clears its reference after transferring ownership, preventing recycling during
JPEG export. The existing generation check prevents old download results from
replacing a newer session's QR. Download failures cannot invoke print recovery.

The printing animation appears before composition/raster preparation and stays
visible until submission. Its seven-second display timer starts at submission;
normal send-completion or print-failure handling can advance the screen earlier.
QR readiness does not advance the printing screen. These paths are shared by
Canon, Epson and thermal session printing.

Verification on a device: run Photobooth with download QR enabled, slow/offline
network and then QR disabled. Check that the printer starts while the animation
is visible, JPEG/gallery output matches the print, delayed QR results appear
on the download screen, and a download failure leaves printing unaffected.
Actual paper feed timing also depends on USB permission and printer readiness.
