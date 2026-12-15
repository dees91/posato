---
screens:
  - id: sync-finished
    setup:
      - flow folder link --path /Users/Shared/posato-sync
    reach:
      - { action: tap, query: { id: session_title } }
    gap: The sync row in Session and its **Sync now** button have no id, and their labels are translated, so no step expands the row and presses **Sync now** in every language. With ids, the reach expands the row, presses **Sync now**, and waits for "This device finished syncing just now."
  - id: sync-running
    setup:
      - flow folder link --path /Users/Shared/posato-sync
    reach:
      - { action: tap, query: { id: session_title } }
    gap: As for sync-finished, and the screenshot has to be taken while the button still reads "Syncing", which lasts about a second; `guide capture` waits a second and a half before it captures.
---
