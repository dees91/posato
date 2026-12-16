---
screens:
  - id: row-menu
    setup:
      - flow set --name Work --website example.com --website example.org
    reach:
      - { action: tap, query: { id: nav_pause_sets } }
      - { action: tap, query: { id: action_back_to_pause_sets }, optional: true, timeoutSeconds: 3 }
      - { action: tap, query: { textContains: "Work,", role: button } }
      - { action: waitFor, state: exists, query: { id: targets_search } }
      - { action: tap, query: { id: targets_website_menu, textContains: example.com, role: button } }
      - { action: waitFor, state: exists, query: { id: targets_daily_limit } }
    markers:
      - n: 1
        query: { id: targets_daily_limit }
  - id: limit-dialog
    setup:
      - flow set --name Work --website example.com --website example.org
    reach:
      - { action: tap, query: { id: nav_pause_sets } }
      - { action: tap, query: { id: action_back_to_pause_sets }, optional: true, timeoutSeconds: 3 }
      - { action: tap, query: { textContains: "Work,", role: button } }
      - { action: waitFor, state: exists, query: { id: targets_search } }
      - { action: tap, query: { id: targets_website_menu, textContains: example.com, role: button } }
      - { action: waitFor, state: exists, query: { id: targets_daily_limit } }
      - { action: tap, query: { id: targets_daily_limit } }
      - { action: waitFor, state: exists, query: { id: targets_budget_30 } }
    markers:
      - n: 2
        query: { id: targets_budget_30 }
      - n: 3
        query: { id: action_save_short }
  - id: session-limit
    setup:
      - flow set --name Work --website example.com --website example.org --budget example.com=30
      - flow session --set Work --minutes 60
    reach:
      - { action: tap, query: { id: session_title } }
      - { action: waitFor, state: exists, query: { id: session_budget_open_5 }, timeoutSeconds: 30 }
      - { action: scrollTo, query: { id: session_budget_open_5 } }
    markers:
      - n: 4
        query: { id: session_budget_open_5 }
  # Spends the day's allowance: capture it one language per run, after a fresh setup.
  - id: window-open
    setup:
      - flow set --name Work --website example.com --website example.org --budget example.com=30
      - flow session --set Work --minutes 60
    reach:
      - { action: tap, query: { id: session_title } }
      - { action: waitFor, state: exists, query: { id: session_budget_open_5 }, timeoutSeconds: 30 }
      - { action: scrollTo, query: { id: session_budget_open_5 } }
      - { action: tap, query: { id: session_budget_open_5 } }
      - { action: waitFor, state: exists, query: { id: session_budget_close } }
    markers:
      - n: 5
        query: { id: session_budget_close }
---

1. Open **Pause sets** and the set that holds the website.
2. Click the menu button at the end of the website's row and choose
   **Daily limit…** {1}.

   ![The menu of example.com: Edit, Open briefly, Daily limit, and Remove](screen:row-menu)

3. Choose how long it may open each day {2}, then click **Save** {3}. The
   row then shows the limit, such as "Up to 30 min a day".

   ![The Daily limit choices for example.com, from 15 minutes to 2 hours](screen:limit-dialog)

4. During a pause, open **Session**. Under **Daily limit**, click **5 min**
   {4}, **10 min**, or **15 min**. A length longer than what is left
   cannot be chosen, and with less than 5 minutes left the only choice is
   **Open for the rest**.

   ![Session during a pause, with 30 minutes of example.com left today](screen:session-limit)

5. The website opens until the time Session shows, and the minutes left
   today drop by the full length you chose. To close it sooner, click **Close now**
   {5}; the window still counts in full.

   ![Session with example.com open, 25 minutes left today, and Close now](screen:window-open)

> [!only mac]
> **Close now** ends the window on every device. If you opened the window on
> this Mac and **Pause notifications** is on, a notification at the window's
> end says that the website is paused again and how many minutes are left
> today; a window closed early gets no notification. The pause page in your
> browser shows the minutes left too.
