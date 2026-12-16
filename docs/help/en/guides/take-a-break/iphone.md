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
---

1. While a scheduled pause runs, open **Session**.
2. Tap **Take a break** {1}.

   ![Session during a scheduled pause, with Take a break and End early](screen:scheduled-pause)

3. In **Take a break?**, choose **5 minutes**, **10 minutes**, or
   **15 minutes**. Session shows "On a break until" and the time the
   pause returns.

4. The pause returns on its own at that time. To return to it sooner,
   tap **End break**.

If **Take a break** cannot be used, Session says why: a break was already
taken in this scheduled pause, or a manual session is running.

> [!only iphone]
> With Posato closed, the pause can return a few minutes after the break
> ends, because iOS decides when Posato's background extension runs.
> When iOS cannot schedule that return, Posato does not start the break
> and says so.
