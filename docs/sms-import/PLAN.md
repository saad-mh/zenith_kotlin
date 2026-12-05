# SMS import plan

Opt-in, on-device import of transactions from bank SMS. Nothing runs in the background and nothing is
added without the user pressing Import. Distribution is the GitHub APK only; a Play Store version is
out of scope for now.

## 1. Flow

1. The user opens Settings > Import from SMS, reads what is accessed, and grants `READ_SMS`.
2. They pick a range: since the last import, this month, or custom dates.
3. The app scans, parses and compares each result with the ledger.
4. A review screen shows four groups:

| Group | Meaning | Selected by default |
|---|---|---|
| New | Nothing in the ledger resembles it | Yes |
| Possible duplicate | Resembles an entry, but not certainly | No |
| Needs a look | Looks like a transaction, but a field could not be read | No (needs the missing fields first) |
| Already in ledger | Confidently matched; will not be added. Collapsed, with a count | No |

5. They edit name (stored in `note`), category, payee, account, type and date, one row or all rows
   from the same counterparty. They can ignore a row.
6. Import saves the selected rows.

## 2. Parsing

No per-bank templates. Each field is extracted on its own, in pure Kotlin.

- **Considered:** scanned messages from alphanumeric business senders only, not personal numbers.
- **Dropped:** OTPs, failed or declined payments, payment requests, future debits ("will be debited"),
  balance-only alerts, offers.
- **Amount:** the `Rs` / `INR` / `₹` figure, excluding balance and limit figures. Stored in paise.
  Other currencies go to Needs a look.
- **Direction:** debit or credit wording.
- **Account:** last 3 or 4 digits after "a/c" or "card".
- **Counterparty:** UPI ID, or the name after "to", "at" or "from".
- **Reference:** UPI or bank reference number.
- **Date:** the date in the text if readable, else the time the SMS arrived.

A missing amount or direction sends the message to Needs a look. A missing account, counterparty or
reference does not.

## 3. No duplicates

Three checks, in order. When unsure, the row is never selected by default.

### 3.1 The same SMS again
Every imported, linked or ignored message is remembered by a hash of its normalized text plus its
arrival time (a pasted message has no time, so the text hash alone is used). Remembered messages are
not offered again. This holds even if the user later deletes the transaction. A "show ignored and
imported" switch brings them back.

### 3.2 Two SMS about one payment
For example, the bank and the UPI app both report it.

- Same reference number, amount and direction: merged into one row.
- No shared reference, but same amount and direction, different senders, within 10 minutes: the
  second goes to Possible duplicate.
- Same sender, different reference numbers: two payments.

This also applies against references remembered from earlier imports.

### 3.3 Already in the ledger
A candidate is an existing entry with the **same amount**, a **compatible type**, a date **within 2
days**, and no conflicting account (both known and different rules it out).

| SMS | Compatible ledger types |
|---|---|
| Debit | `EXPENSE`, `SETTLEMENT_TO`, `TRANSFER_OUT`; a standalone `DUE_TO` (money lent) as possible only |
| Credit | `INCOME`, `SETTLEMENT_FROM`, `TRANSFER_IN` |

- A split is compared by its `EXPENSE` row (the whole amount paid). Its dues are never candidates.
- **Already in ledger:** exactly one candidate, same calendar day, and the account or the counterparty
  agrees (counterparty through a saved rule, the payee name or UPI ID, or the note).
- **Possible duplicate:** any other candidate. The review row shows the existing entry beside the SMS,
  with **Same payment** (link it, add nothing) and **Different, add it**.
- **One entry matches one SMS.** With two identical ₹20 payments in the SMS and one in the ledger, one
  is matched and the other stays up for adding. Closest dates are paired first.
- Linking never changes the existing entry.
- The check runs again inside the database transaction at Import, so an entry added while the review
  was open is not duplicated. Rows that changed group return to review.

## 4. Own transfers and refunds

- Debit and credit of the same amount on two of the user's accounts, close in time: suggested as one
  transfer (`RecordTransfer`). Credit card bill payments are handled the same way.
- If one side is already in the ledger as a transfer, the matching side links to it.
- Refunds and reversals go to Possible duplicate with a "looks like a refund" label.

## 5. Data changes (database 8 to 9)

`sms_records`: `id`, `textHash`, `receivedAt?`, `sender?`, `refNo?`, `amount?`, `isDebit?`, `status`
(`IMPORTED`, `LINKED`, `IGNORED`), `txnId?`.

`txnId` has **no foreign key**: `TransactionDao.upsert` uses `REPLACE`, which deletes and reinserts
the row on every edit and would clear a `SET_NULL` link.

`sms_rules`: `key` (counterparty or account digits, unique), `name?`, `payeeId?`, `categoryId?`,
`accountId?`. Saved from the user's edits and used to prefill later imports.

Raw SMS text is never stored, exported or logged.

Both tables must be added to JSON export and import (`ExportFormat.VERSION` 1 to 2, version 1 files
still readable), `LocalBackupImpl.wipeTables`, and the schema export and migration test.

## 6. Permission and APK distribution

- Add `READ_SMS` only. No `RECEIVE_SMS`, no internet permission.
- Sideloaded installs can be blocked by restricted settings. When the permission is refused, show the
  steps (App info > menu > Allow restricted settings, then grant SMS) and a button to App info.
- Sharing a message to Zenith, or pasting it, works without the permission.
- Keep SMS code in its own package so a later Play build can leave it out.
- README: state that SMS access is optional and read on the device only.

## 7. Build phases

| Phase | Delivers | Done when |
|---|---|---|
| P1 Parser | `domain/sms`: parser and its unit tests | Run on masked real samples; no wrong amount or direction; share read fully is reported |
| P2 Matcher | `domain/sms`: the rules in section 3 and 4 | Each rule above has a unit test |
| P3 Storage | Migration 8 to 9, DAO, repository, rules, export, backup | Migration and backup round-trip tests pass |
| P4 Share and paste | One message to a prefilled add screen, with the duplicate check | Works with no SMS permission |
| P5 Bulk import | Permission screen, range, scan, review, Import | Scanning the same range twice adds nothing; checked on a real phone from the APK |
| P6 Release | README, changelog, GitHub release | Fresh sideload can enable SMS by following the in-app steps |

P1 comes first. P2 and P3 can then run in parallel. Later, only if P1 shows many misses: "teach this
format", where the user taps the amount and counterparty in an unread message.

## 8. Samples

P1 needs 50 to 100 real messages across the user's banks and cards, including OTPs, failures, offers,
refunds and card bill payments. Mask names, phone numbers, UPI IDs, account digits, references and
balances, keeping the layout, before anything is committed. Unmasked samples stay outside the repo.
