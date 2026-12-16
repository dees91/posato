---
screens:
  - id: sync-row
    setup:
      - flow folder link --path /sdcard/PosatoSync --clear
    reach:
      - { action: tap, query: { id: session_title } }
      - { action: scrollTo, query: { id: session_sync_row } }
      - { action: tap, query: { id: session_sync_row } }
      - { action: scrollTo, query: { id: action_sync_now } }
      - { action: waitFor, state: exists, query: { id: action_sync_now } }
    markers:
      - n: 1
        query: { id: action_sync_now }
---

1. Open Posato on this phone.
2. In **Session**, tap the **Folder sync** row and tap **Sync now** {1}.

   ![The sync options in Session, with Sync now](screen:sync-row)

3. Read the row. If it says **Sync needs attention**, follow
   [Sync needs attention](guide:sync-needs-attention). If this phone is not
   linked, link it as [Sync through a folder](guide:folder-sync) describes.
4. Check that the app that keeps the folder in sync, such as Syncthing, has
   brought over the latest files.
5. Make sure both devices have the newest version of Posato.

> [!only android]
> Android syncs only through a folder that another app keeps in sync on
> the phone. Most cloud storage apps for Android do not keep a local folder
> in sync.
