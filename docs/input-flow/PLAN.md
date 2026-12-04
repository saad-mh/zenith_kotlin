# Add transaction: flow and motion plan

## 1. Problems today (`ui/add/AddTransactionFlow.kt`)

- Steps swap with a bare `when`, and the sheet jumps from full height to content height. No motion.
- "Add note", the date chip, "Choose person" and "Paid with" all open the same Details step, which
  shows every field at once.
- For Owed and Paid, the person is asked for on the amount screen, before moving on.
- "Split" appears only once the amount is valid, and jumps away the moment it is tapped.

## 2. New flow

The amount screen is always first. Follow-up screens come only after its main button.

| Entry | Amount screen button | Then |
|---|---|---|
| Expense | Save | none |
| Expense with Split on | Next | Who's sharing > How to split > Save |
| Income | Save | none |
| Owed, Paid | Next | Choose person > Save |
| Edit or repeat | Save (Next if a person is missing) | person chip opens Choose person |

- **Split** becomes an on/off chip, shown for every new expense from the start. Tapping it changes
  only the button label.
- **Choose person** lists people with the current one marked, plus "New person". Tapping selects;
  the Save button at the bottom confirms. It shows the amount and direction ("₹450 · They owe me").
- The person chip is removed from the amount screen for new Owed and Paid entries.
- Back goes one step and keeps everything typed. The system back gesture does the same, and closes
  the sheet only from the amount screen.

## 3. Editing in place

The Details step is removed. The note is typed inside its own chip; date and account change only the
number pad area. The amount, kind switch and chips stay.

| Chip | Lower area shows |
|---|---|
| Add note | The chip itself becomes the text field and the keyboard replaces the number pad. Done or back returns the pad. |
| Date | Today, Yesterday, Pick date. Picking one returns the pad. |
| Paid with | Account chips. Picking one returns the pad. |
| Category | Unchanged: its existing sheet. |

Only one is open at a time. The note's category suggestion keeps working. No extra field or button is
added for the note.

## 4. Motion

| Change | Animation |
|---|---|
| Step forward | New step slides in from the right with a fade; old one leaves left |
| Step back | The reverse |
| Number pad to date or account panel | Fade with a short upward slide |
| Chips or hint text appearing | `animateContentSize` |

- Use the duration and style already chosen in Settings (200, 300 or 400 ms; slide or fade-slide),
  so the sheet matches the rest of the app. Panels use two thirds of that duration.
- The sheet stays full height on every step, so only the content moves.
- Android's "remove animations" setting must leave every change instant and usable. Verify on device.
- Key presses on the number pad get no added delay.

## 5. Code changes

- `AddForm`: add `split: Boolean`, so the toggle survives in the draft. It applies only to a new
  expense.
- A pure function decides the amount screen's button: Save, Next to person, or Next to sharing.
- `AddTransactionFlow`: `AnimatedContent` over the step, a panel state for note, date and account,
  `BackHandler` for both; delete `DetailsStep`.
- New `PersonStep`, reusing `NewPersonRow` and the existing list rows. `WhoStep` and `SplitStep`
  stay, with updated back labels.
- Pass the transition duration and style from navigation to the add sheet.
- `AddTxnViewModel` save functions are unchanged.

## 6. Done when

- Unit tests cover the button decision for every row in section 2.
- Existing tests pass, including screenshot tests (re-record the changed ones).
- On a phone: each flow saves the same rows as before, back behaves as above (check it inside the
  bottom sheet), the keyboard never covers the note field, TalkBack announces the new step, and 200%
  font scale does not clip.

## 7. Order

1. Step animation and fixed sheet height.
2. In-place note, date and account panels; remove Details.
3. Person step for Owed and Paid.
4. Split toggle.

This is independent of the SMS import plan.

## 8. Second round, from use on the phone

- Chips: category and account (or person) on the left, date and Split on the right.
- Category is a drum in the number pad area, replacing its sheet; it loops from five categories up,
  and whatever rests in the middle is chosen.
- Follow-up steps have no sheet title; Back is a chevron beside the heading.
- By items: a trash button sits beside each item's field.
- Custom: each person's row, the user's included, holds a field. Blank fields share what is left and
  show that figure; with none blank the figures must make the total.
- Number pad: "+/." slides in + − × ÷ and the decimal point; × and ÷ are worked first.
