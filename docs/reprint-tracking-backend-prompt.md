# Prompt: support PhotoTags reprint tracking through the existing sales API

Copy the text below into the website/backend project.

---

Implement reprint tracking in the PhotoTags business portal using the existing
`POST /api/devices/transactions/sync` endpoint. Do not create a separate reprint
sync endpoint. Prepare the backend and portal plus an exact Android integration
contract; the Android app does not yet emit these reprint transactions.

## Existing implementation to extend

- `server/device-transactions-sync.js`: validates batches, checks device/business
  pairing, and inserts into `public.transactions` with retry deduplication.
- `api/devices.js` and `vercel.json`: existing route; preserve it.
- `server/business-dashboard.js`: returns business-scoped transaction rows.
- `src/main.jsx`: transaction filters, rows and dashboard metrics.
- `supabase/migrations/202610060001_device_transaction_sync.sql`: transaction
  schema. Its mode constraint currently excludes reprints.
- `supabase/migrations/202610180002_qrph_transaction_sync.sql`: QR Ph payment
  method support, which must remain intact.
- `supabase/one_time_supabase_setup.sql`: keep this synchronized with new migrations.
- Existing sync tests include `test/qrph-transaction-sync.test.js`.

The API currently accepts modes `Photobooth`, `ID Photo`, `Receiptbooth`, methods
`coin`, `voucher`, `qrph`, and statuses `completed`, `failed`. The lowercase
`reprint` already permitted in `payment_sessions.mode` is a different contract;
it does not make transaction synchronization accept reprints.

## Proposed additive API contract

Accept the exact transaction mode `Reprint`. Preserve all existing values.
Add `paymentMethod: "none"` for a reprint with no payment. Permit it only for
zero-amount Reprint records; do not accidentally permit free normal-session sales.
Paid reprints use the existing actual payment method and amount actually charged.
Do not calculate revenue from a configured price when no payment was collected.

Keep existing fields and add optional camelCase fields with corresponding
database columns and dashboard response fields:

- `copiesRequested` / `copies_requested`: integer 1–10 for a new reprint batch.
- `printStatus` / `print_status`: `submitted`, `partial`, `failed`, or `unknown`.
- `originalTransactionId` / `original_transaction_id`: nullable original device
  transaction identifier; do not confuse it with the database row UUID.
- `sourceMode` / `source_mode`: nullable `Photobooth`, `ID Photo`, or `Receiptbooth`.

`printsUsed` is the number of copies whose complete job data was successfully
sent to the printer, bounded by copiesRequested. Count a copy as one output
sheet/receipt, not the number of portraits printed within a sheet. No printer
completion evidence means unknown, not confirmed physical output. A submitted
job must be displayed as "Sent to printer", not "Physically printed".

Keep payment/transaction status distinct from printStatus. A paid transaction
whose print failed still represents money collected unless it was refunded;
do not silently erase that revenue. A free batch uses completed when submitted
or partially submitted, and failed when sending failed. Document the exact
cross-field validation and legacy defaults. New fields must remain nullable
for old clients and historical normal-session rows.

Example free two-copy reprint sent successfully:

```json
{
  "deviceId": "<paired-device-id>",
  "businessId": "<paired-business-uuid>",
  "appVersion": "<installed-version>",
  "platform": "android",
  "transactions": [
    {
      "transactionId": "<one-stable-uuid-for-this-reprint-batch>",
      "occurredAt": "2026-11-04T02:00:00.000Z",
      "mode": "Reprint",
      "paymentMethod": "none",
      "status": "completed",
      "amountCentavos": 0,
      "voucherCode": null,
      "printsUsed": 2,
      "note": "Complimentary saved-photo reprint",
      "copiesRequested": 2,
      "printStatus": "submitted",
      "originalTransactionId": null,
      "sourceMode": "Photobooth"
    }
  ]
}
```

## Persistence, compatibility and isolation

1. Add an additive SQL migration and update the one-time setup script. Preserve
   existing transaction/payment data, RLS and business ownership checks. Do not
   upload photos or device-local file paths just to track a reprint.
2. Keep `(device_id, transaction_id)` idempotency and the existing response:
   `{ "ok": true, "accepted": [], "duplicates": [], "failed": [] }`.
   One batch gets one stable ID across offline retries. Replaying it must never
   increment money or copy totals again. A deliberate subsequent reprint gets
   a new ID, even for the same saved image.
3. The existing endpoint is insert-only on duplicates. Use a single finalized
   batch record, not an initial pending record followed by a silently ignored
   update. Android must persist a local job journal before sending and finalize
   it from matching per-job results. After a crash with an uncertain outcome,
   record unknown rather than inventing completed copies. Do not re-send the
   physical print merely because transaction sync is being retried.
4. Resolve an optional original transaction only within the paired business and
   the correct device identity. Missing linkage must not reject a valid standalone
   reprint; cross-business references must not expose another business's data.
5. Validate types, bounds, mode/method combinations, printStatus and copies.
   For legacy transactions lacking the new fields, preserve current behavior.

## Portal/dashboard

Add Reprint to the mode filter and distinguish free/admin copies from paid
reprints. Show requested copies, copies sent, print status, amount, payment method,
device, occurrence time, optional source mode/original transaction, and sync data
where available. Keep monetary sales and print fulfillment metrics separate.

Show reprint batch count, submitted-copy count, failed/partial/unknown batches,
and paid-reprint revenue. Free copies increase reprint activity but add zero
revenue. Paid reprints contribute only their new charge once; never add the
original sale's revenue again. Do not describe a free batch as a paid sale.
Use the same date/device filters and business reporting timezone consistently.

The current dashboard fetches at most 1,000 transactions. Do not present that
truncated list as a complete period total: use server-side aggregates/pagination
for accurate reprint totals over the selected reporting period.

## Tests and delivery

Cover zero-price reprints, paid reprints, requested-vs-sent copy counts, partial
and failed sends, unknown outcomes, duplicate retries, offline catch-up batches,
business isolation, invalid payloads, and compatibility with older normal sale
payloads and QR Ph transactions. Verify free copies do not inflate revenue and
failed printing does not erase a real payment. Run tests and the website build.

Return the changed files, SQL migration/setup updates, exact accepted JSON and
response examples, dashboard behavior, test results, and deployment steps.
Prepare the work locally; do not deploy online or apply production migrations
without an explicit deployment request.

Also provide an Android handoff describing the fields and per-job callbacks
needed to log gallery reprint batches in the local dashboard and SQLite journal,
queue them for the existing offline sync, and prevent duplicate local records.
The gallery reprint flow currently sends jobs without creating transactions;
backend work alone will not make those reprints appear. Do not backfill invented
history for reprints the app never recorded, and do not assume old gallery files
can be linked to original transactions if no durable association exists.
