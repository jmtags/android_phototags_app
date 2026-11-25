const fs = require('node:fs');
const path = require('node:path');
const assert = require('node:assert/strict');
const website = process.argv[2] || 'C:/codes/Android_PHOTOTAGS_WEBSITE';
const { normalizeTransaction } = require(path.join(website, 'server/device-transactions-sync'));
const cases = fs.readFileSync('app/build/reprint-contract-cases.jsonl', 'utf8').trim().split('\n').map(JSON.parse);
assert.equal(cases.length, 120);
for (const [index, item] of cases.entries()) {
  const result = normalizeTransaction({
    transactionId: `android-reprint-contract-${index}`, occurredAt: '2026-11-04T02:00:00.000Z',
    mode: 'Reprint', paymentMethod: 'none', amountCentavos: 0, voucherCode: null,
    note: 'Saved-photo reprint; physical output unconfirmed', originalTransactionId: null, sourceMode: null,
    ...item,
  });
  assert.equal(result.error, undefined, JSON.stringify({item, error: result.error}));
  assert.equal(result.row.prints_used, item.printsUsed);
  assert.equal(result.row.copies_requested, item.copiesRequested);
  assert.equal(result.row.print_status, item.printStatus);
  assert.equal(result.row.amount_centavos, 0);
  assert.equal(result.row.raw_payload, null);
}
console.log(`All ${cases.length} Android-generated finalized outcomes pass the portal's production transaction validator.`);
