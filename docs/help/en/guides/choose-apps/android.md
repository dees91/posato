---
screens:
  - id: apps-tab
    setup:
      - flow set --name Work --website example.com
    reach:
      - { action: tap, query: { id: nav_pause_sets } }
      - { action: tap, query: { id: action_back_to_pause_sets }, optional: true, timeoutSeconds: 3 }
      - { action: tap, query: { textContains: "Work,", role: button } }
      - { action: waitFor, state: exists, query: { id: targets_category_apps } }
      - { action: tap, query: { id: targets_category_apps } }
      - { action: waitFor, state: exists, query: { id: targets_choose_apps } }
    markers:
      - n: 1
        query: { id: targets_category_apps }
      - n: 2
        query: { id: targets_choose_apps }
---

1. Open **Pause sets** and the set.
2. Tap **Apps** {1}, then **Choose apps** {2}.

   ![The Apps tab of the Work set with Choose apps](screen:apps-tab)

3. In the list of apps, tick the ones to pause and tap **Choose**.
4. The apps appear on the Apps tab. To remove one, tap the menu button at
   the end of its row and choose **Remove**.

> [!only android]
> During a pause a paused app is covered by a pause screen, which can take
> about a second to appear. The launcher, Settings, the phone app, and
> Posato cannot be paused, so the list leaves them out.
