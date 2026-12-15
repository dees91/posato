---
screens:
  - id: sync-linked
    reach:
      - { action: tap, query: { id: session_title } }
    gap: The iCloud row in Session has no id, and its label is translated, so no step expands it in every language. The screen also needs the test iPhone linked to an iCloud workspace with a long history, which no `setup` command creates in one step.
---
