---
screens:
  - id: sync-finished
    setup:
      - flow folder link --path /Users/Shared --clear
    reach:
      - { action: tap, query: { id: session_title } }
      - { action: scrollTo, query: { id: session_sync_row } }
      - { action: tap, query: { id: session_sync_row } }
      - { action: scrollTo, query: { id: action_sync_now } }
      - { action: tap, query: { id: action_sync_now } }
      - { action: waitFor, state: disabled, query: { id: action_sync_now }, optional: true, timeoutSeconds: 3 }
      - { action: waitFor, state: enabled, query: { id: action_sync_now }, timeoutSeconds: 30 }
  - id: sync-running
    setup:
      - flow folder link --path /Users/Shared --clear
    reach:
      - { action: tap, query: { id: session_title } }
      - { action: scrollTo, query: { id: session_sync_row } }
      - { action: tap, query: { id: session_sync_row } }
      - { action: scrollTo, query: { id: action_sync_now } }
    gap: The screenshot has to be taken while **Sync now** still reads "Syncing", which lasts about a second in a new folder workspace, and `guide capture` waits a second and a half after the reach before it captures.
---
