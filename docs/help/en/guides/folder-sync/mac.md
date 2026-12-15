---
screens:
  - id: folder-steps
    reach:
      - { action: tap, query: { id: session_title } }
    gap: The iCloud row on Session has no id, and its label is translated, so no step opens it in every language. `QUALITY-029` gives it an id; the reach then scrolls to it, taps it, and waits for `sync_folder_use`.
    markers:
      - n: 1
        query: { id: sync_folder_use }
  - id: linked
    setup:
      - flow folder link --path /Users/Shared
    reach:
      - { action: tap, query: { id: session_title } }
    gap: The Folder sync row on Session has no id, and its label is translated, so no step opens it in every language. `QUALITY-029` gives it an id; the reach then scrolls to it, taps it, and waits for `sync_folder_add_device`. On a Mac whose iCloud row is offered, `flow folder link` cannot reach the folder field either, so the setup also waits for `QUALITY-029`.
    markers:
      - n: 2
        query: { id: sync_folder_add_device }
---

1. Check that the app that syncs the folder runs on this Mac and on your
   other devices. If this Mac syncs through iCloud, remove that workspace
   first.
2. Open **Session** and click **iCloud**. Below the iCloud options, under
   "Or sync through a folder instead of iCloud.", the folder steps
   appear.
3. Under "Choose the shared folder", type the folder's path in **Folder
   path** and click **Use this folder** {1}.

   ![The folder steps under iCloud: the folder path and the workspace](screen:folder-steps)

4. If the folder holds no workspace yet, click **Create workspace**.
   Posato creates it, the row becomes **Folder sync**, and this Mac is
   linked.
5. To add another device, click **Add a device** {2} and follow
   [Add a device with a pairing code](guide:pairing-code).

   ![Folder sync after the workspace is created, with Add a device](screen:linked)

If the folder already holds a workspace, step 2 asks for a pairing code
instead of offering **Create workspace**: get the code from a device in
the workspace, as the pairing-code guide shows.
