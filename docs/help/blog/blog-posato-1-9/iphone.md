---
screens:
  - id: limit-dialog
    setup:
      - flow set --name Work --website example.com --website example.org
    reach:
      - { action: tap, query: { id: nav_pause_sets } }
      - { action: tap, query: { id: pause_set_row, near: { text: Work } } }
      - { action: swipeLeft, query: { textContains: example.com, role: button, near: { text: example.com, role: text } } }
      - { action: tap, query: { id: targets_daily_limit } }
      - { action: waitFor, state: exists, query: { id: targets_budget_30 } }
  - id: pause-notice
    reach:
      - { action: tap, query: { id: session_title } }
    gap: The notice is a system notification that appears when a pause starts on another Apple device. Taking it needs a Mac clone on the same iCloud workspace to start the pause and a capture of the iPhone's notification banner, which `guide capture` does not do yet.
---
