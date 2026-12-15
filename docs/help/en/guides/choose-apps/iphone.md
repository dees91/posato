---
screens:
  - id: apps-tab
    setup:
      - flow set --name Work --website example.com
    reach:
      - { action: tap, query: { id: nav_pause_sets } }
      - { action: tap, query: { id: pause_set_row, near: { text: Work } } }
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
2. Tap **Apps** {1}, then **Choose apps** {2}. If Posato asks for Screen
   Time access, allow it.

   ![The Apps tab of the Work set with Choose apps](screen:apps-tab)

3. In the list that opens, choose the apps and tap **Save**. **Cancel**
   keeps your earlier choice.
4. The Apps tab shows how many apps you chose. To change them, tap
   **Choose apps** again. **Clear selection** removes every app from the
   set on this iPhone.

> [!only iphone]
> The list of apps belongs to Screen Time, so Posato knows only how many
> apps you chose, not which ones. Choose single apps: a whole category is
> refused. This iPhone pauses up to 50 apps at once.
