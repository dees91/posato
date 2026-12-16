---
screens:
  # The schedule starts if the capture runs on a weekday between 06:00 and 06:30: capture at another time.
  - id: history
    setup:
      - flow schedule --name Mornings --start 06:00 --end 06:30 --days weekdays
    reach:
      - { action: tap, query: { id: nav_schedules } }
      - { action: scrollTo, query: { id: history_title } }
      - { action: waitFor, state: exists, query: { id: history_title } }
    gap: On an iPhone with a 12-hour clock, `flow schedule` fails in the setup, because the hour wheel has no `06`. The reach works once the command sets the hour on either clock.
    markers:
      - n: 1
        query: { id: history_title }
---

1. Open **Schedules** and scroll below the list to **History** {1}. If
   the grid is hidden, tap **History** to show it; tap it again to hide it.

   ![History in Schedules, with the grid of weeks and its legend](screen:history)

2. Each column is a week, and each mark a day: a filled square for **Ran
   as planned**, a ring for **Ended early**, and a dot for **No scheduled
   pause**.
3. To delete the days recorded on this iPhone, tap **Clear history** below
   the grid, then **Clear**. Your schedules do not change.
