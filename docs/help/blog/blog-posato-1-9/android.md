---
screens:
  - id: subdomain-paused
    setup:
      - flow set --name Work --website example.com
      - flow session --set Work
    reach:
      - { action: tap, query: { id: session_title } }
    gap: The screen to show is the browser blocking `news.example.com` during the pause. It belongs to the browser, not to Posato, and `guide capture` takes only Posato's own screens.
---
