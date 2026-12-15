---
# The driver's sample of the HELP-001 format (docs/help/README.md) for `guide capture`, on every platform; the
# published guide's own files live under docs/help/en/guides/daily-limit/.
# The row's menu button has no id; it is the second button whose label holds the synthetic example.com, after
# the row itself, in every language. Session shows its Daily limit choices a moment after it
# opens, so the reach waits for them.
screens:
  - id: row-menu
    setup:
      - flow set --name Work --website example.com --website example.org
    reach:
      - { action: tap, query: { id: nav_pause_sets } }
      - { action: tap, query: { id: action_back_to_pause_sets }, optional: true, timeoutSeconds: 3 }
      - { action: tap, query: { textContains: "Work,", role: button } }
      - { action: waitFor, state: exists, query: { id: targets_search } }
      - { action: tap, query: { textContains: example.com, role: button, index: 1 } }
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
      - { action: tap, query: { textContains: example.com, role: button, index: 1 } }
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
---
