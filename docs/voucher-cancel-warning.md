# Voucher session cancellation confirmation

PhotoTags 0.2.102 (113) remembers that the active capture session was paid by voucher. This marker is independent of the coin reader toggle and the coin amount, so voucher-only booths display the correct confirmation.

Pressing Cancel or Back during a voucher-paid camera session displays:

> Cancel voucher session?
>
> Cancelling will void the voucher credit used for this session. It cannot be refunded or used again.

Stay (or dismissing the dialog) continues the existing session. The camera countdown pauses while the dialog is open and restarts when the guest stays. A camera warmup callback that arrives during the dialog defers its countdown until the guest decides. Duplicate confirmation dialogs are suppressed. Leave Anyway follows the existing cancel flow without returning the already-redeemed credit.

This is a warning about the credit redeemed for this session. Additional unused credits on a multi-print voucher retain their existing balance. The change does not alter redemption, expiry, transaction records, server sync, photo capture drivers, or printer output. The existing cash-session warning remains unchanged. The same paid-session Back guard also applies at the existing review/decoration stages.

The voucher-session marker is reset when starting a new session, cancelling a pending payment, completing a non-voucher payment, beginning QR Ph fulfillment, or confirming exit. Countdown callbacks are cleared when the camera stops.

Device checks: redeem a voucher with coin payment disabled; press camera Cancel and verify the warning and paused countdown; choose Stay and verify capture resumes without a second voucher debit; cancel again and choose Leave Anyway; confirm the spent credit is not returned and any other unused voucher credits remain available. Repeat via Back, with coin payment enabled, and after switching to a cash/free session. Confirm all existing camera types use their normal capture flow.

Validation: Android debug build and all 125 existing unit tests passed. APK metadata, ZIP integrity, and matching archive hash verified. Source comparisons confirm unchanged camera binding/capture functions, voucher redemption/printing, and shared print dispatch. No physical device UI test was performed.
