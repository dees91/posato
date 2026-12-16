---
screens:
  - id: websites
    setup:
      - flow set --name Work --website example.com --website example.org
    reach:
      - { action: tap, query: { id: nav_pause_sets } }
      - { action: tap, query: { id: pause_set_row, near: { text: Work } } }
      - { action: waitFor, state: exists, query: { id: targets_search } }
    markers:
      - n: 1
        query: { id: action_add_short }
  - id: row-actions
    setup:
      - flow set --name Work --website example.com --website example.org
    reach:
      - { action: tap, query: { id: nav_pause_sets } }
      - { action: tap, query: { id: pause_set_row, near: { text: Work } } }
      - { action: waitFor, state: exists, query: { id: targets_search } }
      - { action: swipeLeft, query: { textContains: example.com, role: button, near: { text: example.com, role: text } } }
      - { action: waitFor, state: exists, query: { id: action_remove } }
    markers:
      - n: 2
        query: { id: action_remove }
---

1. Open **Pause sets** and the set.
2. In **Add websites**, type a domain such as example.com, and tap **Add**
   {1}. To add several websites, paste them all and tap **Add** once.
   Posato then says how many it added and how many were already on the
   list.

   ![The Work set with the Add websites field and two websites](screen:websites)

3. Each website gets its own row. Under it, Posato shows "Also pauses
   www.example.com", and the row covers every subdomain of the website
   too.
4. To change a website, tap its row, edit the domain, and tap **Save
   changes**.
5. To remove a website, swipe left on its row and tap **Remove** {2}.

   ![The actions of example.com](screen:row-actions)

> [!only iphone]
> The iPhone paused subdomains through Screen Time before Posato 1.9 too.
> It pauses up to 25 websites at once.
