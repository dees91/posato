---
screens:
  - id: sync-row
    setup:
      - flow folder link --path C:\Users\Public --clear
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

1. Open Posato on this computer.
2. In **Session**, click the **Folder sync** row and click **Sync now** {1}.

   ![The sync options in Session, with Sync now](screen:sync-row)

3. Read the row. If it says **Sync needs attention**, follow
   [Sync needs attention](guide:sync-needs-attention). If this computer is
   not linked, link it as [Sync through a folder](guide:folder-sync)
   describes.
4. Check that the service that keeps the folder in sync, such as Dropbox,
   OneDrive, or Syncthing, has brought over the latest files.
5. Make sure both devices have the newest version of Posato.

> [!only windows]
> Posato picks up changes only while it runs. Close its window instead of
> quitting it, and turn on **Open Posato at login** in About Posato, so it
> keeps running.
