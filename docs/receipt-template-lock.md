# Receiptbooth template lock

## Version 0.2.81 (92)

With **Lock admin receipt template** enabled, Start skips the entire template/
Ready to take photos page and opens live capture. Licensed paid sessions still
complete the existing coin, voucher, or QR Ph gate first; QR-only payments keep
their automatic QR display. The existing one-print starting quantity is used
when the locked flow skips the pre-capture selection screen. The Admin template
and frame count remain in use, and the optional decoration page is unchanged.

Cancelling camera/payment, returning from decoration, or a capture-load error
returns locked sessions to the landing page rather than exposing the skipped
template selector. A new session still requires Start; cancellation cannot
automatically reopen the camera or payment gate. With the lock off, the current
receipt selection and pre-payment print-count controls remain available.

Device checks: start free and paid locked sessions; verify direct camera or
payment followed by camera, test QR-only automatic display, cancel camera and
each payment method, finish/retake photos and optional decoration, and start a
new session. Disable the lock and verify the selector returns. Test portrait
and landscape. No connected Android device is available for these UI checks.

## Earlier behavior (0.2.74)

Version 0.2.74 hides the receipt template section and all pre-capture receipt
previews when **Lock admin receipt template** is on. Step 1 instead displays
**Ready to take photos** and the existing **Start Camera** action. The saved
Admin layout remains the layout used for capture and printing.

The first step stays available so paid sessions can still select their print
count before starting the camera and entering the payment flow.

Manual device checks:

1. Enable the lock in Admin, save, and open Receiptbooth. In both portrait and
   landscape, verify Step 1 has no Receipt Template heading, carousel, or blank
   receipt preview.
2. Start the camera and complete a session. Verify the saved Admin frame count
   and layout are used in the finished receipt.
3. With payments enabled on an eligible device, verify print-count selection
   and payment still work before capture.
4. Turn the lock off and verify the receipt carousel returns, with the selected
   receipt preview also shown in landscape.

These device checks require a connected Android device or emulator.
