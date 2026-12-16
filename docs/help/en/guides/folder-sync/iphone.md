---
screens:
  - id: folder-steps
    reach:
      - { action: tap, query: { id: session_title } }
      - { action: scrollTo, query: { id: session_sync_row } }
      - { action: tap, query: { id: session_sync_row } }
      - { action: scrollTo, query: { id: sync_folder_browse } }
      - { action: waitFor, state: exists, query: { id: sync_folder_browse } }
    markers:
      - n: 1
        query: { id: sync_folder_browse }
---

1. Check that the folder is in iCloud Drive or another place that the
   Files app shows and that syncs with your other devices. If this iPhone
   syncs through iCloud, remove that workspace first.
2. Open **Session** and tap **iCloud**. Below the iCloud options, under
   "Or sync through a folder instead of iCloud.", the folder steps
   appear.
3. Under "Choose the shared folder", tap **Choose folder…** {1}, find
   the folder, and tap **Open**.

   ![The folder steps under iCloud: the folder and the workspace](screen:folder-steps)

4. If the folder holds no workspace yet, tap **Create workspace**. Posato
   creates it, the row becomes **Folder sync**, and this iPhone is linked.
5. To add another device, tap **Add a device** and follow
   [Add a device with a pairing code](guide:pairing-code).

If the folder already holds a workspace, Posato asks for a pairing code
instead of offering **Create workspace**: get the code from a device in
the workspace, as the pairing-code guide shows.

> [!only iphone]
> The iPhone reads and writes the folder when you open Posato, not while
> it is closed.
