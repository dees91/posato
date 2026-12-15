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
      - { action: tap, query: { textContains: "Work,", role: button } }
    gap: The menu button of a website row has no id, and its label is translated, so no step opens it in every language. `DESIGN-007` gives it an id; the reach then ends with a tap on it and a wait for `targets_daily_limit`.
---
