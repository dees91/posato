---
screens:
  - id: list
    reach:
      - { action: tap, query: { id: nav_pause_sets } }
      - { action: waitFor, state: exists, query: { id: action_new_set } }
    markers:
      - n: 1
        query: { id: action_new_set }
  - id: set-page
    setup:
      - flow set --name Work --website example.com --website example.org
    reach:
      - { action: tap, query: { id: nav_pause_sets } }
      - { action: tap, query: { id: pause_set_row, near: { text: Work } } }
      - { action: waitFor, state: exists, query: { id: targets_search } }
    markers:
      - n: 2
        query: { id: targets_category_apps }
  - id: set-actions
    setup:
      - flow set --name Work --website example.com --website example.org
    reach:
      - { action: tap, query: { id: nav_pause_sets } }
      - { action: waitFor, state: exists, query: { id: pause_set_row, near: { text: Work } } }
      - { action: swipeLeft, query: { id: pause_set_row, near: { text: Work } } }
      - { action: waitFor, state: exists, query: { id: action_duplicate } }
    markers:
      - n: 3
        query: { id: action_duplicate }
---

1. Open **Pause sets**. The list shows each set with its number of
   websites, and the default set is marked Default.

   ![Pause sets with My set and the New set button](screen:list)

2. Tap **New set** {1}, type a name, and tap **Save**. The new set opens.
3. Add the websites the set pauses, and on its **Apps** tab {2} choose the
   apps it pauses on this iPhone. The guides
   [Add websites](guide:add-websites) and
   [Choose apps](guide:choose-apps) have the steps.

   ![The Work set with example.com and example.org on its Websites tab](screen:set-page)

4. To change a set, swipe left on its row and tap **Rename**,
   **Duplicate** {3}, or **Delete**. **Duplicate** adds a copy with the
   same websites and this iPhone's apps.

   ![The actions of the Work set after a swipe: Rename, Duplicate, and Delete](screen:set-actions)

5. To make a set the default, open it, tap the menu button at the top, and
   tap **Make default**.
6. To use a set, choose it under **Pause set** when you start a session,
   or in a schedule.

**Delete** asks first. If schedules use the set, the question also asks
which set they should use from now on, and Posato moves them there before
it deletes the set.
