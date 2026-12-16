---
screens:
  - id: session-daily-limit
    setup:
      - flow set --name Work --website example.com --website example.org --budget example.com=30
      - flow session --set Work
    reach:
      - { action: tap, query: { id: session_title } }
      - { action: scrollTo, query: { id: session_budget_open_5 } }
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
---
