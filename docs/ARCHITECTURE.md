# Architecture

## Data (Room, `app/.../data`)

Tables: `notes`, `note_tags`, `blocks`, `schedules`, `items`, `stores`, `item_stores`, `purchases`.

Why tags and schedules are their own tables: one note can be #Shopping and #Appointment at once, each with its own time. A table per note type could not do that.

Why shopping lines point at `items`: one item (Telma 40) is linked to every store that sells it and every list it appears on. Copying it per store would mean ticking one copy leaves the others behind.

### Ready for sync and Google login (not built yet)

Every row has:

| Column | Purpose later |
|---|---|
| `id` (random UUID) | Two phones never create the same id, so rows merge without clashes |
| `updatedAt` | Last writer wins when the same row changed on two phones |
| `deletedAt` | Deletes are tombstones, so other phones learn a row is gone |
| `ownerId` (null for now) | Filled in once Google login exists |

Schemas are exported to `app/schemas`. Pitfall: never add `fallbackToDestructiveMigration()`; it wipes every note on the first schema change. Write a `Migration` and a test against the exported schema instead.

Money is stored as whole paise (`Long`), never `Double`. Times are epoch milliseconds; repeat maths happens in local time (`java.time`) so "every month at 8:00" stays at 8:00.

## Logic (`core`)

| File | Rule |
|---|---|
| `RepeatCalculator` | From-when-done vs fixed dates. Fixed repeats count from the first date, so the 31st does not drift to the 28th. |
| `Money` | Parses ₹198, Rs 40, 1,30,200; rejects junk; formats with Indian grouping. |
| `PriceMath` | Estimate for unticked lines (unpriced lines counted, not added as zero); "ask for" price = lowest of the last 6 buys. |
| `ReminderPlanner` | Alert times from offsets, snooze options, daylight-saving gaps. |
| `TodayPlanner` | What shows in Today: due today, overdue, or early reminder already started. |
| `BuyAgainRanker` | Due items first (90% of the usual gap), then by how often bought. |
| `AutoTagger` | Price -> #Shopping, clock time -> #Appointment, deadline words -> #Task. Off by default. |

## Reminders (`app/.../reminders`)

- One alarm per schedule, always for the next moment it should ring. When it rings, the next one is set.
- Exact alarms when the user has allowed "Alarms & reminders", otherwise inexact (may be minutes late) with a banner on Home. We do not use `USE_EXACT_ALARM`: Play only allows it for alarm-clock and calendar apps.
- Alarms are set again after reboot, app update, clock change and time zone change.
- Done on a repeating note moves the date and clears its ticks for the next round. Purchases are kept.
