# Android reprint tracking — 0.2.86 (97)

Saved-gallery reprints now create one durable batch before printing. The local
SQLite v3 migration preserves previous sales and adds a reprint journal plus
transaction fields for requested copies, print outcome and business/device binding.
No historical reprints are invented or backfilled.

One stable batch UUID and its copy indices identify the jobs. Copies are prepared
and dispatched serially using a snapshot of the printer settings. Canon, Epson,
USB thermal and Bluetooth have optional per-job observers. Full transport sends
are counted by these observers, not global status text, the animation, queueing
or the number of portraits on a sheet. Duplicate results are ignored.

Sending is journaled before transport output. Finalization and the transaction
insert commit in one SQLite transaction. A failed/uncertain job stops unsent
copies. Complete prior sends remain counted. On restart unfinished outcomes
become unknown; physical printing is never automatically replayed by recovery
or sync retries. Late results cannot alter finalized batches.

Dashboard cards show reprint batches, copies sent and batches needing review.
Recent transactions show sent/requested copies and submitted/partial/failed/unknown
status. “Sent” does not claim the printer physically produced paper. Free gallery
copies contribute zero revenue and do not increase the paid transaction count.
The gallery currently does not collect payment; the configured reprint price is
not fabricated as a charge. Existing payment flows retain their current behavior.

Finalized rows use the existing `/api/devices/transactions/sync` endpoint, exact
mode `Reprint`, payment method `none`, amount 0 and the deployed nullable metadata
contract. Original transaction/source mode are null when the gallery has no durable
association. Photos and local file paths are not uploaded for tracking.

Only a licensed installation paired to the original business and device sends its
records. An offline paired installation keeps that identity. Reprints made without
pairing remain local rather than moving to a later business. Re-pairing cannot
silently transfer historical records. Accepted/duplicate acknowledgements mark
only IDs in the submitted batch as synced. Partial rejection stays queued.
Additional batches drain automatically; failures retry once a minute while the
Activity is alive, and existing resume/manual sync triggers remain available.
New pending records and less-retried records take priority so old rejected rows
cannot permanently block newer reprints from syncing.
Reporting day boundaries and transaction timestamps display in Asia/Manila.

Verification includes JVM job-accounting/observer tests, production SQLite
migration/query checks against Python SQLite, and 120 Android-generated finalized
outcome payloads checked against the website's actual transaction validator.
The existing website test suite checks API routing, SQL constraints, offline
idempotency and business isolation. No synthetic sales are posted to production.
The user confirmed the backend and SQL migration are already live.

Device acceptance still required: reprint two copies, check local copies and sync
status, refresh the paired portal; retry with no network then restore connectivity;
disconnect during a copy and restart an unfinished batch. There is no connected
Android printer available for physical/live end-to-end verification here.
