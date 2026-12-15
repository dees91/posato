---
screens:
  - id: remove-button
    setup:
      - flow folder link --path C:\Users\Public
    reach:
      - { action: tap, query: { id: session_title } }
    gap: The Folder sync row on Session has no id, and its label is translated, so no step opens it in every language. `QUALITY-029` gives it an id; the reach then scrolls to it, taps it, and waits for `sync_remove_workspace`.
    markers:
      - n: 1
        query: { id: sync_remove_workspace }
---

1. Open **Session** and click **Folder sync**.
2. Click **Remove workspace** {1}.

   ![The sync options with Remove workspace](screen:remove-button)

3. Posato asks first. Click **Remove workspace** to remove it, or
   **Keep workspace** to keep syncing.
4. Posato shows "Removing workspace…" while it works, then that the
   workspace is removed from this computer.
5. On each of your other devices, remove the old workspace too. To sync
   again, create a new workspace and add the devices with a pairing code.

> [!only windows]
> Removing an older workspace can take a few minutes.
