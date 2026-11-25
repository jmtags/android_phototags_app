# Native business QR Ph — PhotoTags 0.2.78 (89)

Admin > Payments > **Online payments (QR Ph)** has a persisted **Enable QR Ph
payments on this device** switch, default off. It cannot override licensing,
business pairing, server disabling, inactive business, or Test mode. The section
shows saved-key status, merchant mode, webhook configuration, refresh errors,
and last successful refresh. Saved configuration is not called verified.
The Open business dashboard button, Test QR display button, and QR Ph payments
to review section are hidden from Admin Payments. Saved jobs and reconciliation
remain active internally; hiding the section does not delete payment records.

Use the existing PhotoTags business dashboard to save the merchant credentials
and webhook signing secret; Android never collects those secrets. Devices without
a stored payment token must re-pair with a fresh code. Existing working QR Ph
pairing is retained on upgrade.
The token is encrypted using an Android Keystore AES/GCM key in noBackupFilesDir,
bound to the device/business, rotated on pairing and removed on unpairing.
Pairing and all payment requests share the existing configured API origin.

Settings refresh on Admin Payments entry, pairing, app resume (throttled), and
before creating any QR. Failed refreshes clear readiness. Customer QR is offered
only for a freshly refreshed Live merchant. Test-mode merchant settings cannot
start a customer session or print.

The existing Photobooth, ID Photo, and Receiptbooth pre-session gates include
QR Ph alongside enabled coin/voucher methods. The existing reprint path does
not have a payment target/gate, so this change does not introduce a new reprint
gate. Partial coin credit is returned to existing reusable credit before QR;
it is never combined with QR payment on one job.

When QR Ph is enabled and both coin and voucher payments are disabled, the
payment gate immediately starts QR creation with no payment-method button.
This skips the selection screen and its preliminary settings request; the
required fresh settings check still runs once before creating the QR. Multiple
enabled payment methods retain the existing selection screen. The QR still
depends on merchant/API/network response time; no QR is generated in advance
for a different job, price, or customer.

## Durability and lifecycle

- Before create, a fsynced journal saves a UUID, original device/business,
  backend mode, integer PHP amount, target, quantity and immutable print settings
  snapshot. Uncertain create requests retry the identical body/request UUID;
  session IDs in error responses are saved before the error is surfaced.
- Returned session/request IDs, amount, currency, mode, QR flow and merchant
  mode must all match. QR images are decoded directly from Base64 data URIs or
  downloaded over HTTPS with no redirects. FIT_CENTER preserves the quiet zone.
- One poll runs at a time, about every five seconds. Errors back off to 15/30
  seconds. Polling pauses when backgrounded. Expired display time does not prove
  failure; only backend reconciliation settles the payment.
- A verified Live paid response is journaled before a durable fulfillment claim.
  The saved settings must still match. The local transaction uses method qrph,
  a stable session-based transaction ID, and session/request IDs in its note.
  Failure to save the transaction prevents continuation.
- The claim remains unfinished until the existing printer reports success.
  Failed/interrupted sessions, process restart and changed settings require
  Admin review. This is not a guarantee of exactly-once physical printing:
  hardware output and local persistence cannot be one atomic transaction.
- Leaving explicitly warns that it does not cancel/refund the provider payment.
  The job remains abandoned and is reconciled for Admin review, never transferred
  to another customer or automatically fulfilled after a restart. Pairing changes
  warn about unresolved jobs and preserve them.

## Backend sync compatibility — additional deployment needed

The deployed native payment contract was already present, as confirmed by the
owner. Unauthenticated probes of payment-settings, create and status at the
configured origin all returned 401 device_auth_required with valid-shaped
requests. No authenticated QR or merchant charge was created during these probes.
These checks do not independently verify database migration state or credentials.

Inspection found that transaction sync still accepted only coin/voucher and its
database constraint excluded qrph. A local compatibility patch is prepared in
the website project:

- `server/device-transactions-sync.js` accepts qrph alongside coin/voucher.
- `supabase/migrations/202610180002_qrph_transaction_sync.sql` extends the method
  constraint. It is also included in `supabase/one_time_supabase_setup.sql`.
- `test/qrph-transaction-sync.test.js` checks QR IDs/amount and old methods.

Apply this **additional migration** and deploy the API patch before relying on
QR transaction uploads. Until then the Android QR transactions stay pending in
the existing sync queue rather than being mislabeled as coins/vouchers. Existing
coin/voucher rows retain their normal upload behavior. Platform license checkout
is unchanged. No website deployment or APK publication is performed here.

## Validation

The final debug APK build passed. All 29 Android tests (17 new QR Ph tests plus
12 existing tests) and all 28 website/API tests passed. No Android device was
connected, so Keystore/device UI, real QR scanning and physical printing have
not been verified end to end.

Android unit tests cover settings restrictions/staleness, token validation,
Base64 decoding, durable pre-request writes, identical-request retries, uncertain
create/session recovery, network loss during polling, all payment-detail mismatch
checks, pending beyond countdown, test-mode restrictions, late paid results,
restart recovery, duplicate paid responses, changed snapshots, hidden screens,
completed journals, authentication errors and rate limiting.

The website test suite also exercises native payment creation/reconciliation,
webhooks, pairing/token authentication, existing license checkout and QR downloads.

Still requires a connected Android device and merchant account:

1. Enable the local switch, pair with a fresh code and refresh setup; verify Off
   stays Off after restart and server disabling always hides customer QR.
2. In merchant Test mode, verify customer QR payment remains unavailable and no
   camera or print starts.
3. Switch merchant to Live, refresh and perform a controlled payment in each
   existing booth gate, with receipt quantities and pricing checked.
4. Background/rotate/restart and disconnect networking during create/status.
   Reconcile the original job; never produce another session from duplicate paid.
5. Leave before paying, then pay late; verify Admin review and no auto-start.
6. Confirm coin/voucher payments, retained coin credit and transaction uploads
   after deploying the additional transaction-sync migration and API patch.
7. Interrupt the app during capture/printing; review the saved paid job and
   verify no automatic reprint. Complete a normal print and check its journal.
8. Enable QR Ph and disable both coin/voucher methods. Start each booth mode;
   verify the QR starts loading automatically with no Pay with QR Ph button.
   Check network calls show one settings refresh before create. Enable coins or
   vouchers again and verify customers still see the payment-method selection.
9. Check Admin Payments has the QR Ph on/off switch and refresh control, with
   no review section, Open business dashboard button, or Test QR display button.

References: the website's `docs/business-paymongo-payments.md`, Android's
[Keystore documentation](https://developer.android.com/privacy-and-security/keystore),
and [PayMongo QR Ph documentation](https://docs.paymongo.com/docs/payment-acceptance-qr-ph-api).
