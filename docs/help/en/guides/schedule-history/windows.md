---
screens:
  # The schedule starts if the capture runs on a weekday between 06:00 and 06:30: capture at another time.
  - id: history
    setup:
      - flow set --name Work --website example.com
      - flow schedule --name Mornings --start 06:00 --end 06:30 --days weekdays --set Work
    reach:
      - { action: tap, query: { id: nav_schedules } }
      - { action: tap, query: { id: action_back_to_schedules }, optional: true, timeoutSeconds: 3 }
      - { action: waitFor, state: exists, query: { id: action_add_schedule } }
      - { action: scrollTo, query: { id: history_title } }
      - { action: waitFor, state: exists, query: { id: history_title } }
    markers:
      - n: 1
        query: { id: history_title }
---

1. Open **Schedules** and scroll below the list to **History** {1}. If
   the grid is hidden, click **History** to show it; click it again to hide it.

   ![History in Schedules, with the grid of weeks and its legend](screen:history)

2. Each column is a week, and each mark a day: a filled square for **Ran
   as planned**, a ring for **Ended early**, and a dot for **No scheduled
   pause**.
3. To delete the days recorded on this computer, click **Clear history** below
   the grid, then **Clear**. Your schedules do not change.
