---
new_in: "1.9"
screens:
  - id: websites
    setup:
      - flow set --name Work --website example.com --website example.org
    reach:
      - { action: tap, query: { id: nav_pause_sets } }
      - { action: tap, query: { id: action_back_to_pause_sets }, optional: true, timeoutSeconds: 3 }
      - { action: tap, query: { textContains: "Work,", role: button } }
      - { action: waitFor, state: exists, query: { id: targets_search } }
    markers:
      - n: 1
        query: { id: action_add_short }
  - id: row-actions
    setup:
      - flow set --name Work --website example.com --website example.org
    reach:
      - { action: tap, query: { id: nav_pause_sets } }
      - { action: tap, query: { id: action_back_to_pause_sets }, optional: true, timeoutSeconds: 3 }
      - { action: tap, query: { textContains: "Work,", role: button } }
      - { action: waitFor, state: exists, query: { id: targets_search } }
      - { action: tap, query: { id: targets_website_menu, textContains: example.com, role: button } }
      - { action: waitFor, state: exists, query: { id: action_remove } }
    markers:
      - n: 2
        query: { id: action_remove }
---

1. Open **Pause sets** and the set.
2. In **Add websites**, type a domain such as example.com, and click **Add**
   {1}. To add several websites, paste them all and click **Add** once.
   Posato then says how many it added and how many were already on the
   list.

   ![The Work set with the Add websites field and two websites](screen:websites)

3. Each website gets its own row. Under it, Posato shows "Also pauses
   www.example.com", and the row covers every subdomain of the website
   too.
4. To change a website, click its row, edit the domain, and click **Save
   changes**.
5. To remove a website, click the menu button at the end of its row and choose **Remove** {2}.

   ![The actions of example.com](screen:row-actions)

> [!only linux]
> A browser with its own DNS over HTTPS can still open a subdomain, but not
> the website or its www name. If this computer does not resolve names
> through systemd-resolved, or uses DNS over TLS, strict DNSSEC, or a VPN
> that handles every name, Posato pauses only the website and its www
> name.
