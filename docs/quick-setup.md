# Quick Setup (0.2.73)

Select a kiosk mode in Admin to open its Quick Setup wizard.

## Remembering and saving settings

Selecting Receiptbooth keeps the current printer and print orientation. Opening
Quick Setup no longer replaces a selected VOZY G80 with the Deli printer.
The current camera, printer, Bluetooth connection/device/quality, template,
visibility, retries, and payment selections populate the wizard.

Every selection saves automatically. The selected kiosk mode is also saved when
opening its wizard. Changes remain saved after Exit, Android Back, reopening the
wizard, or restarting PhotoTags. Quick Setup updates the Admin snapshot as it
saves, so subsequently pressing Admin Cancel does not undo these saved choices.
This autosave behavior applies to Quick Setup; other Admin controls retain their
existing save behavior.

## Template and Retry

- Photobooth includes **Photobooth Template** (select the default layout) and
  **Visible in Photobooth Mode** (choose customer-visible templates).
- Photobooth and Receiptbooth both include **Visible Cute Icon Groups**. This
  edits the existing shared visibility setting for both modes.
- Existing admin template locks and retake retry controls remain available.
- The new sections collapse independently and keep their expansion state while
  moving between wizard steps. Changing a selection preserves the scroll position.
- Existing validation keeps at least one template and one cute icon group visible.

## Payment

All Quick Setup modes include **Accept voucher codes** and **Show voucher amount
label**, alongside coin payments. The status card shows coins, vouchers, both,
or payment off. These switches use the same immediate persistence as Admin's
payment controls. They do not create voucher codes or bypass payment eligibility.

**Done** finishes the wizard. **Exit** or Android Back returns to Admin with the
selections already saved. No separate Save or Done action is required to retain
a Quick Setup selection.

## Manual checks

1. Photobooth: open Template and Retry, choose a default template, change visible
   templates and cute icon groups, visit Payment, return, and check the selections
   and expanded sections remain intact. Long lists should not jump to the top
   when changing a selection.
2. Try hiding the last template or icon group; one must remain selected.
3. Enable vouchers with coins disabled: the status must say vouchers are enabled.
   Toggle the voucher amount label and finish with Done.
4. Restart PhotoTags and verify the template, visibility, and payment settings in
   their normal Admin panels. On an eligible device, verify voucher entry appears
   in the customer payment flow and respects the amount label toggle.
5. Receiptbooth: verify cute icon groups and voucher settings are available in its
   wizard, without the Photobooth-only template sections. Verify the shared icon
   choices agree with Photobooth.
6. ID Photo: verify the payment controls remain available and no Photobooth template
   or cute icon visibility sections appear.
7. Select VOZY G80 and Bluetooth Quality, exit before Done, then reopen Receiptbooth
   Quick Setup. Verify that VOZY, the paired printer, quality, and print orientation
   are retained. Repeat after restarting PhotoTags.
8. Change the camera timer, retries, a template, and an icon group. Exit without
   Done, close Admin with Cancel, restart, and verify the saved values remain.
9. Switch kiosk modes and reopen Receiptbooth. Verify mode selection does not
   silently change the printer or force portrait print orientation.
