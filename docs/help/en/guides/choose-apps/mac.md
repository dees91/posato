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
2. Click **Apps** {1}, then **Choose apps** {2}.

   ![The Apps tab of the Work set with Choose apps](screen:apps-tab)

3. In the window that opens, choose an app and click **Choose**. To choose
   several at once, Command-click them.
4. The apps appear on the Apps tab. To remove one, click the menu button
   at the end of its row and choose **Remove**.

> [!only mac]
> Posato cannot pause itself or system components such as Finder. During
> a pause, Posato quits the paused apps, so unsaved work in them can be
> lost. This Mac pauses up to 64 apps at once.
