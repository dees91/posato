---
screens:
  - id: row-actions
    setup:
      - flow set --name Work --website example.com --website example.org
    reach:
      - { action: tap, query: { id: nav_pause_sets } }
      - { action: tap, query: { id: pause_set_row, near: { text: Work } } }
      - { action: swipeLeft, query: { textContains: example.com, role: button, near: { text: example.com, role: text } } }
      - { action: waitFor, state: exists, query: { id: targets_daily_limit } }
    markers:
      - n: 1
        query: { id: targets_daily_limit }
  - id: limit-dialog
    setup:
      - flow set --name Work --website example.com --website example.org
    reach:
      - { action: tap, query: { id: nav_pause_sets } }
      - { action: tap, query: { id: pause_set_row, near: { text: Work } } }
      - { action: swipeLeft, query: { textContains: example.com, role: button, near: { text: example.com, role: text } } }
      - { action: tap, query: { id: targets_daily_limit } }
      - { action: waitFor, state: exists, query: { id: targets_budget_30 } }
    markers:
      - n: 2
        query: { id: targets_budget_30 }
      - n: 3
        query: { id: action_save_short }
  - id: session-limit
    setup:
      - flow set --name Work --website example.com --website example.org --budget example.com=15
      - flow session --set Work --minutes 60
    reach:
      - { action: scrollTo, query: { id: session_budget_open_5 } }
    markers:
      - n: 4
        query: { id: session_budget_open_5 }
  - id: window-open
    setup:
      - flow set --name Work --website example.com --website example.org --budget example.com=15
      - flow session --set Work --minutes 60
    reach:
      - { action: scrollTo, query: { id: session_budget_open_5 } }
      - { action: tap, query: { id: session_budget_open_5 } }
      - { action: waitFor, state: disabled, query: { id: session_budget_open_15 } }
---

1. Open **Pause sets** and the set that holds the website.
2. Swipe left on the website and tap **Daily limit…** {1}.

   ![The actions of example.com after a swipe: Remove, Open briefly, and Daily limit](screen:row-actions)

3. Choose how long it may open each day {2}, then tap **Save** {3}. The
   row now reads "Up to 30 min a day".

   ![The Daily limit choices for example.com, from 15 minutes to 2 hours](screen:limit-dialog)

4. During a pause, open **Session**. Under **Daily limit**, tap **5 min**
   {4}, **10 min**, or **15 min**. A length longer than what is left
   cannot be chosen.

   ![Session during a pause, with 15 minutes of example.com left today](screen:session-limit)

5. The website opens until the time Session shows, and the minutes left
   today drop by the whole window.

   ![Session with example.com open and 10 minutes left today](screen:window-open)

> [!only iphone]
> When the window ends, a notice says that the website is paused again,
> without the minutes left. The website is paused again even when Posato
> is closed.
