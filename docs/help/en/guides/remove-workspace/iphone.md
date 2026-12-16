---
screens:
  - id: remove-button
    reach:
      - { action: tap, query: { id: session_title } }
    gap: 'The Folder sync row on Session has no id, and its label is translated, so no step opens it in every language. `QUALITY-029` gives it an id; the reach then scrolls to it, taps it, and waits for `sync_remove_workspace`. On an iPhone no setup command links a workspace: a folder is chosen in the Files picker, which no scenario drives yet, and `flow icloud link` runs only in a Mac VM.'
    markers:
      - n: 1
        query: { id: sync_remove_workspace }
---

1. Open **Session** and tap **iCloud**, or **Folder sync** if this iPhone
   syncs through a folder.
2. Tap **Remove workspace** {1}.

   ![The sync options with Remove workspace](screen:remove-button)

3. When Posato asks, tap **Remove workspace** to remove it, or
   **Keep workspace** to keep syncing.
4. Posato shows "Removing workspace…" while it works, then that the
   workspace is removed from this iPhone.
5. On each of your other devices, remove the old workspace too. To sync
   again through iCloud, tap **Sync with iCloud** on each device; through a
   folder, create a new workspace and add the devices with a pairing code,
   as [Sync through a folder](guide:folder-sync) describes.
