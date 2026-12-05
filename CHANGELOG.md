# Changelog

## 2.3

### Updates
- Zenith can update itself from its GitHub releases: check from Settings > About, or switch on weekly checks

### Notes
- Requires Android 12 or newer. Installs over 2.2 and keeps its data. Install this one by hand; later releases
  can come through the app. Google Play Protect may ask to scan an update first.
- This adds the internet permission, used only to look for and download updates. None of your data is sent.

## 2.2

### Import from SMS (optional)
- Scan the bank messages on the phone for this month, a custom range or since the last import, review what was
  found, then import the rows you choose
- Entries already in the ledger are not added again, and look-alikes are left unticked for you to decide
- Money moved between your own accounts is offered as a transfer
- Share a bank message to Zenith, or paste one, to get a filled-in add screen
- Zenith remembers the account, name and category you chose for a merchant
- Imported payments start with a category from your history or a built-in list of common merchants

### Settings
- Imports and exports each have their own screen

### Notes
- Requires Android 12 or newer. Installs over 2.1 and keeps its data. Exports now include what was remembered
  from messages, and older exports can still be read.
- Reading the inbox needs the SMS permission, asked for only if you use it. Message text is never stored.
  There is still no internet permission.

## 2.1

### Adding a transaction
- The amount comes first; people and splitting follow as their own steps
- The note, date, account and category are edited in place, with a rotating category picker
- A calculator slides out of the number pad

### Lists
- A row is named by its note, or else its category. Tap to edit, swipe left to delete, long press for details

### Overview and Insights
- Whole cards open their pages, marked by a chevron, and Recent is a card
- Insights shows the month's latest transactions, with the whole month a tap away, and the three people you
  record most
- Figures and charts move together when the month changes

### Settings
- Haptics, with a switch
- Animation can be Off, or 100 to 400 ms, with a fade-only screen style. The default is now 200 ms

### Versions
- The version reads release.build, for example 2.1.7

### Notes
- Requires Android 12 or newer. Installs over 2.0 and keeps its data.
- Haptics adds the vibration permission. There is still no internet permission.

## 2.0

The first release of the native Android app.

### What it does
- Expenses, income, money owed both ways and settlements, with arithmetic entry and repeat
- Splitting an expense equally, by items or by custom amounts
- Accounts, categories with icons, and a default category per kind (fixed or last used)
- Monthly budgets with a gauge, per-category tiles and an even-pace marker
- Insights: cash flow, spend per day, six-month trend and category share
- People: running balances, history, reminders and a shareable statement, optionally bolded for WhatsApp
- CSV and JSON export, encrypted backup and restore
- Light, dark and monochrome themes; large-font layouts
- Offline: no account and no internet permission

### Notes
- Requires Android 12 or newer.
- Not an upgrade of the earlier Zenith app, and not signed with its key: export from the old app before removing it.
- Builds installed from source are signed differently from the release. Back up inside the app before
  switching, because Android requires an uninstall in between.
