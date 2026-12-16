---
screens:
  - id: remove-button
    setup:
      - flow folder link --path /Users/Shared
    reach:
      - { action: tap, query: { id: session_title } }
    gap: The Folder sync row on Session has no id, and its label is translated, so no step opens it in every language. `QUALITY-029` gives it an id; the reach then scrolls to it, taps it, and waits for `sync_remove_workspace`. On a Mac whose iCloud row is offered, `flow folder link` cannot reach the folder field either, so the setup also waits for `QUALITY-029`.
    markers:
      - n: 1
        query: { id: sync_remove_workspace }
---

1. Open **Session** and click **iCloud**, or **Folder sync** if this Mac
   syncs through a folder.
2. Click **Remove workspace** {1}.

   ![The sync options with Remove workspace](screen:remove-button)

3. When Posato asks, click **Remove workspace** to remove it, or
   **Keep workspace** to keep syncing.
4. Posato shows "Removing workspace…" while it works, then that the
   workspace is removed from this Mac.
5. On each of your other devices, remove the old workspace too. To sync
   again through iCloud, click **Sync with iCloud** on each device; through a
   folder, create a new workspace and add the devices with a pairing code,
   as [Sync through a folder](guide:folder-sync) describes.

> [!only mac]
> Removing an older workspace can take a few minutes.
