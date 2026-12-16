---
screens:
  - id: list
    reach:
      - { action: tap, query: { id: nav_schedules } }
      - { action: tap, query: { id: action_back_to_schedules }, optional: true, timeoutSeconds: 3 }
      - { action: waitFor, state: exists, query: { id: action_add_schedule } }
    markers:
      - n: 1
        query: { id: action_add_schedule }
  - id: editor
    reach:
      - { action: tap, query: { id: nav_schedules } }
      - { action: tap, query: { id: action_back_to_schedules }, optional: true, timeoutSeconds: 3 }
      - { action: waitFor, state: exists, query: { id: action_add_schedule } }
      - { action: tap, query: { id: action_add_schedule } }
      - { action: waitFor, state: exists, query: { id: schedule_starts_at } }
    markers:
      - n: 2
        query: { id: schedule_starts_at }
  # The schedule starts if the capture runs on a weekday between 06:00 and 06:30: capture at another time.
  - id: saved
    setup:
      - flow set --name Work --website example.com
      - flow schedule --name Mornings --start 06:00 --end 06:30 --days weekdays --set Work
    reach:
      - { action: tap, query: { id: nav_schedules } }
      - { action: tap, query: { id: action_back_to_schedules }, optional: true, timeoutSeconds: 3 }
      - { action: waitFor, state: exists, query: { id: action_add_schedule } }
      - { action: waitFor, state: exists, query: { textContains: Mornings } }
---

1. Open **Schedules** and click **Add schedule** {1}.

   ![Schedules with the Add schedule button](screen:list)

2. Type a name under **Schedule name**, and choose the set the schedule
   pauses. Posato chooses the default set for you.
3. Under **Repeat on**, choose the days. Posato proposes the weekdays.
4. Click the start time {2}, set it, and click **Done**. Set the end time
   the same way.

   ![A new schedule with its name, set, days, and times](screen:editor)

5. Leave **Schedule on** switched on and click **Save schedule**.
6. The schedule appears in the list with the day and time of its next
   start.

   ![The Mornings schedule in the list with its next start](screen:saved)

7. To turn a schedule off for a while, use its switch. Its menu, at the end
   of the row, has **Edit**, **Skip next**, and **Delete**.

> [!only mac]
> Schedules start only on a Mac that finished the one-time setup, and only
> while Posato is running; closing its window keeps it running. Until the
> setup is done, Schedules shows **Set up this Mac** instead of **Add
> schedule**, and a Mac that has not allowed schedules to start on their
> own shows **Allow schedules to start on this Mac**.
