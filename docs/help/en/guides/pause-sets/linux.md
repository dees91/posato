---
screens:
  - id: list
    reach:
      - { action: tap, query: { id: nav_pause_sets } }
      - { action: tap, query: { id: action_back_to_pause_sets }, optional: true, timeoutSeconds: 3 }
      - { action: waitFor, state: exists, query: { id: action_new_set } }
    markers:
      - n: 1
        query: { id: action_new_set }
  - id: new-set
    reach:
      - { action: tap, query: { id: nav_pause_sets } }
      - { action: tap, query: { id: action_back_to_pause_sets }, optional: true, timeoutSeconds: 3 }
      - { action: tap, query: { id: action_new_set } }
      - { action: waitFor, state: exists, query: { id: action_save_short } }
    markers:
      - n: 2
        query: { id: action_save_short }
  - id: set-page
    setup:
      - flow set --name Work --website example.com --website example.org
    reach:
      - { action: tap, query: { id: nav_pause_sets } }
      - { action: tap, query: { id: action_back_to_pause_sets }, optional: true, timeoutSeconds: 3 }
      - { action: tap, query: { textContains: "Work,", role: button } }
      - { action: waitFor, state: exists, query: { id: targets_search } }
    markers:
      - n: 3
        query: { id: targets_category_apps }
  - id: set-menu
    setup:
      - flow set --name Work --website example.com --website example.org
    reach:
      - { action: tap, query: { id: nav_pause_sets } }
      - { action: tap, query: { id: action_back_to_pause_sets }, optional: true, timeoutSeconds: 3 }
      - { action: waitFor, state: exists, query: { id: action_new_set } }
    gap: The menu button at the end of a set's row has no id, and its label "More actions for Work" is translated, so no step opens it in every language. `QUALITY-029` gives it an id; the reach then taps it for Work and waits for `action_make_default`.
    markers:
      - n: 4
        query: { id: action_make_default }
---

1. Open **Pause sets**. The list shows each set with its number of
   websites, and the default set is marked Default.

   ![Pause sets with My set and the New set button](screen:list)

2. Click **New set** {1}, type a name, and click **Save** {2}. The new set
   opens.

   ![The New set dialog with a Name field](screen:new-set)

3. Add the websites the set pauses, and on its **Apps** tab {3} choose the
   apps it pauses on this computer. The guides
   [Add websites](guide:add-websites) and
   [Choose apps](guide:choose-apps) have the steps.

   ![The Work set with example.com and example.org on its Websites tab](screen:set-page)

4. To change a set, click the menu button at the end of its row and choose
   **Rename**, **Duplicate**, **Make default** {4}, or **Delete**.
   **Duplicate** adds a copy with the same websites and this computer's apps.

   ![The menu of the Work set](screen:set-menu)

5. To use a set, choose it under **Pause set** when you start a session,
   or in a schedule.

**Delete** asks first. If schedules use the set, the question also asks
which set they should use from now on, and Posato moves them there before
it deletes the set.
