"""Check production migration/query SQL against SQLite without an Android device."""
import re
import sqlite3
from pathlib import Path

source = Path('app/src/main/java/com/phototags/MainActivity.kt').read_text(encoding='utf-8')
database = sqlite3.connect(':memory:')
database.execute('''CREATE TABLE transactions (
 id INTEGER PRIMARY KEY AUTOINCREMENT, transaction_id TEXT NOT NULL UNIQUE,
 timestamp_millis INTEGER NOT NULL, mode TEXT NOT NULL, payment_method TEXT NOT NULL,
 status TEXT NOT NULL, amount_centavos INTEGER NOT NULL, voucher_code TEXT,
 prints_used INTEGER NOT NULL, note TEXT NOT NULL, sync_status TEXT NOT NULL DEFAULT 'pending',
 synced_at_millis INTEGER, sync_attempts INTEGER NOT NULL DEFAULT 0,
 last_sync_error TEXT NOT NULL DEFAULT '')''')
database.execute("INSERT INTO transactions(transaction_id,timestamp_millis,mode,payment_method,status,amount_centavos,prints_used,note) VALUES ('legacy',1,'Photobooth','coin','completed',5000,1,'old sale')")
upgrade = source.split('if (oldVersion < 3) {', 1)[1].split('createReprintJournal(db)', 1)[0]
for statement in re.findall(r'db\.execSQL\("([^"]+)"\)', upgrade):
    database.execute(statement)
journal = re.search(r'"""(CREATE TABLE IF NOT EXISTS reprint_batches .*?)"""', source, re.S).group(1)
database.execute(journal)
assert database.execute('SELECT amount_centavos,copies_requested,print_status,business_id,device_id FROM transactions WHERE transaction_id="legacy"').fetchone() == (5000, None, None, None, None)
for transaction_id, business_id, device_id in [('mine','A','device-1'),('other-business','B','device-1'),('other-device','A','device-2'),('unpaired','','device-1')]:
    database.execute('''INSERT INTO transactions(transaction_id,timestamp_millis,mode,payment_method,status,
    amount_centavos,prints_used,note,copies_requested,print_status,business_id,device_id)
    VALUES (?,2,'Reprint','none','completed',0,2,'free',2,'submitted',?,?)''', (transaction_id,business_id,device_id))
pending = source.split('fun pendingSync(', 1)[1].split('"""', 2)[1]
rows = database.execute(pending, ('synced','A','device-1','100')).fetchall()
assert {row[0] for row in rows} == {'legacy','mine'}
mine = next(row for row in rows if row[0] == 'mine')
assert mine[13:17] == (2,'submitted','A','device-1'), mine
# Previously rejected rows must not starve a newly finalized reprint.
database.execute("UPDATE transactions SET sync_status='failed', sync_attempts=5 WHERE transaction_id='legacy'")
first = database.execute(pending, ('synced','A','device-1','1')).fetchone()
assert first[0] == 'mine', first
# Verify the fresh-install schema also exposes every column read by the app.
fresh = sqlite3.connect(':memory:')
ddl = re.search(r'"""\s*(CREATE TABLE transactions \(.*?)"""', source, re.S).group(1)
fresh.execute(ddl)
fresh.execute(journal)
fresh.execute(pending, ('synced','A','device-1','100'))
print('SQLite checks passed: v2 history preserved, v3/fresh schemas valid, cursor mapping correct, business/device isolation enforced.')
