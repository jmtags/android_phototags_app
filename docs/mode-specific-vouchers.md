# Mode-specific vouchers — 0.2.109 (120)

In **Admin > Payments > Create Voucher Batch**, choose one required booth mode:
Photobooth, Receiptbooth, ID Photo or Newspaper Booth. There is no all-modes option.
The whole batch receives that mode. The Admin list and newly printed voucher
slips display the mode; the print prompt also identifies the selected mode.

The existing local voucher JSON now stores a `mode` field using the customer-mode
enum name. The eight-character codes and QR payloads are unchanged. The mode is
checked against the local voucher record, so changing QR text cannot grant a
different mode. Existing scanner and manual-entry paths share redemption checks.

As requested, old vouchers without a mode require Admin assignment before use.
Their codes, remaining print credits, event names and expiration values are
preserved. In the voucher list, select **Assign mode**, choose a booth mode, then
confirm the assignment. The mode is saved with the existing record; already
printed codes still work after assignment. Unknown, invalid and Live Camera mode
values are treated as unassigned rather than accepted for every booth.

A wrong-mode attempt shows, for example, **Voucher is for Photobooth only**. An
unassigned voucher asks the customer to contact Admin. Rejected attempts do not
deduct credits or start capture. Expired or insufficient vouchers are still
rejected and remain visible to Admin. Failed attempts use the existing transaction
journal. Successful entries also record the assigned voucher mode in their note.

Photobooth, ID Photo and Newspaper Booth each use one print credit per session.
Receiptbooth uses the selected physical copy count. New mode restrictions do not
change these costs, coin or QR Ph payment flows, or any printer/camera drivers.
Voucher issuance and balance tracking remain local to the issuing device. No
website API or database migration is needed for this change.

## Validation

Completed: Android build and all **187 unit tests** passed (0 failures, errors or
skips). The final APK's package/version, ZIP integrity, v2 signature and voucher
mode controls were verified. All existing application source files except
MainActivity match the baseline; the new voucher model contains redemption policy.
Twelve existing capture, printer dispatch, coin/QR payment and voucher cost/expiry
methods inside MainActivity also match the baseline. No device was connected, so
physical UI/scanning/printing checks remain necessary.

APK: `PhotoTags-0.2.109-mode-vouchers-debug.apk`, 86,009,981 bytes, SHA-256
`B02574447D388242FC29ACE03AFF2FFCCEE0FDBA9A992AD505B6F13FFFCAE0ED`.

Run `:app:testDebugUnitTest :app:assembleDebug`. Voucher policy tests exercise all
16 issue-mode/redemption-mode combinations, missing/unknown mode restoration,
legacy assignment with details preserved, repeated receipt copy deductions,
newspaper page credits, expiry, insufficient/depleted balances and invalid costs.
Existing QR generation/recognition, scanner gating, payment, camera and printer
tests remain in the suite.

Device checks: create a batch in each mode; confirm the mode is displayed in Admin
and on a printed slip; scan and type each code in its own mode and another mode;
verify rejected attempts preserve credits; restart and repeat; assign an old
voucher and confirm its existing printed QR works without losing credits or
changing expiry. Confirm an accepted voucher starts the normal capture flow once.
