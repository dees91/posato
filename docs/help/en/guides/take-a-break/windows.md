---
screens:
  - id: scheduled-pause
    reach:
      - { action: tap, query: { id: session_title } }
      - { action: waitFor, state: exists, query: { id: action_take_a_break } }
    gap: No setup command starts a scheduled pause at capture time, because `flow schedule` takes fixed times and the pause must start a few minutes after the setup. `QUALITY-029` adds a way to start one; the reach then works as written.
    markers:
      - n: 1
        query: { id: action_take_a_break }
  - id: break-question
    reach:
      - { action: tap, query: { id: session_title } }
      - { action: waitFor, state: exists, query: { id: action_take_a_break } }
      - { action: tap, query: { id: action_take_a_break } }
      - { action: waitFor, state: exists, query: { id: action_cancel_break } }
    gap: As for scheduled-pause.
    markers:
      - n: 2
        query: { id: action_break_10 }
---

1. While a scheduled pause runs, open **Session**.
2. Click **Take a break** {1}.

   ![Session during a scheduled pause, with Take a break and End early](screen:scheduled-pause)

3. In **Take a break?**, choose **5 minutes**, **10 minutes** {2}, or
   **15 minutes**. Session shows "On a break until" and the time the
   pause returns.

   ![The Take a break question with its three lengths](screen:break-question)

4. The pause returns on its own at that time. To return to it sooner,
   click **End break**.

If **Take a break** cannot be used, Session says why: a break was already
taken in this scheduled pause, or a manual session is running.

> [!only windows]
> If this computer slept through the end of the break, the pause returns
> within about a minute after it wakes.
