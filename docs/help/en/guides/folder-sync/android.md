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
  - id: linked
    setup:
      - flow folder link --path /sdcard/PosatoSync --clear
    reach:
      - { action: tap, query: { id: session_title } }
      - { action: scrollTo, query: { id: session_sync_row } }
      - { action: tap, query: { id: session_sync_row } }
      - { action: scrollTo, query: { id: sync_folder_add_device } }
      - { action: waitFor, state: exists, query: { id: sync_folder_add_device } }
    markers:
      - n: 2
        query: { id: sync_folder_add_device }
---

1. Check that the app that syncs the folder, such as Syncthing, keeps a
   folder on this phone in sync with your other devices.
2. Open **Session** and tap **Folder sync**.
3. Under "Choose the shared folder", tap **Choose folder…** {1}. In
   Android's folder picker, open the folder, tap **Use this folder**, and
   tap **Allow**.

   ![Folder sync with its two steps: the folder and the workspace](screen:folder-steps)

4. If the folder holds no workspace yet, tap **Create workspace**. Posato
   creates it, and this phone is linked.
5. To add another device, tap **Add a device** {2} and follow
   [Add a device with a pairing code](guide:pairing-code).

   ![Folder sync after the workspace is created, with Add a device](screen:linked)

If the folder already holds a workspace, Posato asks for a pairing code
instead of offering **Create workspace**: get the code from a device in
the workspace, as the pairing-code guide shows.

> [!only android]
> The folder must be a folder on this phone that another app keeps in
> sync, such as Syncthing; most cloud storage apps for Android keep no
> such folder. Posato can open only the folder you choose. Android's own
> folders, such as Download, cannot be chosen.
