---
screens:
  - id: remove-button
    setup:
      - flow folder link --path C:\Users\Public --clear
    reach:
      - { action: tap, query: { id: session_title } }
      - { action: scrollTo, query: { id: session_sync_row } }
      - { action: tap, query: { id: session_sync_row } }
      - { action: scrollTo, query: { id: sync_remove_workspace } }
      - { action: waitFor, state: exists, query: { id: sync_remove_workspace } }
    markers:
      - n: 1
        query: { id: sync_remove_workspace }
---

1. Open **Session** and click **Folder sync**.
2. Click **Remove workspace** {1}.

   ![The sync options with Remove workspace](screen:remove-button)

3. When Posato asks, click **Remove workspace** to remove it, or
   **Keep workspace** to keep syncing.
4. Posato shows "Removing workspace…" while it works, then that the
   workspace is removed from this computer.
5. On each of your other devices, remove the old workspace too. To sync
   again, create a new workspace and add the devices with a pairing code.

> [!only windows]
> Removing an older workspace can take a few minutes.
