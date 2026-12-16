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
      - { action: waitFor, state: exists, query: { id: targets_open_briefly } }
    markers:
      - n: 1
        query: { id: targets_open_briefly }
  - id: rule-dialog
    setup:
      - flow set --name Work --website example.com --website example.org
    reach:
      - { action: tap, query: { id: nav_pause_sets } }
      - { action: tap, query: { id: action_back_to_pause_sets }, optional: true, timeoutSeconds: 3 }
      - { action: tap, query: { textContains: "Work,", role: button } }
      - { action: waitFor, state: exists, query: { id: targets_search } }
      - { action: tap, query: { id: targets_website_menu, textContains: example.com, role: button } }
      - { action: waitFor, state: exists, query: { id: targets_open_briefly } }
      - { action: tap, query: { id: targets_open_briefly } }
      - { action: waitFor, state: exists, query: { id: targets_window_period_60 } }
    markers:
      - n: 2
        query: { id: targets_window_period_60 }
      - n: 3
        query: { id: targets_window_length_10 }
      - n: 4
        query: { id: action_save_short }
  - id: session-windows
    setup:
      - flow set --name Work --website example.com --website example.org --window example.com=60/10
      - flow session --set Work --minutes 60
    reach:
      - { action: tap, query: { id: session_title } }
      - { action: waitFor, state: exists, query: { textContains: example.com } }
---

1. Open **Pause sets** and the set that holds the website.
2. Click the menu button at the end of the website's row and choose **Open
   briefly…** {1}.

   ![The menu of example.com: Edit, Open briefly, Daily limit, and Remove](screen:row-menu)

3. Under **Every**, choose how often it opens, such as **1 hour** {2}.
   Under **For**, choose how long it stays open, such as **10 minutes**
   {3}. The sentence below says when it will open. Then click **Save**
   {4}. The row then shows the rule, such as "Opens every hour for 10
   min".

   ![The Open briefly choices for example.com, every hour for 10 minutes](screen:rule-dialog)

4. During a pause, open **Session**. It lists the website with the time it
   opens, or the time it is open until. If no window
   is left in this pause, the website is not listed.

   ![Session during a pause, with when example.com opens next](screen:session-windows)

5. To stop the rule, open **Open briefly…** for the website again and
   click **Don't open**.

> [!only mac]
> When a window ends, Posato also closes the connections it relays for
> the website, not only new page loads.
