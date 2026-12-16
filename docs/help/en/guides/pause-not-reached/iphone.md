---
screens:
  - id: sync-row
    reach:
      - { action: tap, query: { id: session_title } }
    gap: The iCloud and Folder sync row in Session has no id, and its label is translated, so no step expands it in every language; the screen also needs a linked workspace. `QUALITY-029` gives the row an id and links a folder in `setup` with `flow folder link`; the reach then taps the row and waits for `action_sync_now`.
    markers:
      - n: 1
        query: { id: action_sync_now }
---

1. Open Posato on this iPhone. A pause from another device arrives when
   Posato opens.
2. In **Session**, tap the **iCloud** row, or **Folder sync** if you sync
   through a folder, and tap **Sync now** {1}.

   ![The sync options in Session, with Sync now](screen:sync-row)

3. Read the row. If it says **Sync needs attention**, follow
   [Sync needs attention](guide:sync-needs-attention). If this iPhone is
   not linked, link it as [Sync an iPhone and a Mac](guide:sync-iphone-and-mac)
   or [Sync through a folder](guide:folder-sync) describes.
4. Make sure both devices have the newest version of Posato.

> [!only iphone]
> With folder sync, the iPhone syncs the folder only when you open
> Posato.
