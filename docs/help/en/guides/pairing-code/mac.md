---
screens:
  - id: add-device
    setup:
      - flow folder link --path /Users/Shared --clear
    reach:
      - { action: tap, query: { id: session_title } }
      - { action: scrollTo, query: { id: session_sync_row } }
      - { action: tap, query: { id: session_sync_row } }
      - { action: scrollTo, query: { id: sync_folder_add_device } }
      - { action: waitFor, state: exists, query: { id: sync_folder_add_device } }
    markers:
      - n: 1
        query: { id: sync_folder_add_device }
  - id: code
    setup:
      - flow folder link --path /Users/Shared --clear
    reach:
      - { action: tap, query: { id: session_title } }
      - { action: scrollTo, query: { id: session_sync_row } }
      - { action: tap, query: { id: session_sync_row } }
      - { action: scrollTo, query: { id: sync_folder_add_device } }
      - { action: tap, query: { id: sync_folder_add_device } }
      - { action: waitFor, state: exists, query: { id: sync_folder_code_done } }
    markers:
      - n: 2
        query: { id: sync_folder_code_done }
---

To add another device from this Mac, once it is in the workspace:

1. Open **Session** and click **Folder sync**, then **Add a device** {1}.

   ![Folder sync with Add a device](screen:add-device)

2. The pairing code window shows a QR code and the code. Click **Copy
   link** to copy the link, or type the code from this screen on the other
   device.

   ![The pairing code with its QR code, Copy link, and Done](screen:code)

3. Once the other device has joined, click **Done** {2}.

To add this Mac to a workspace:

4. Open **Session** and click **iCloud**, then choose your copy of the same
   folder in **Folder path** and click **Use this folder**.
5. Under "Type the pairing code", type the code, or paste the copied link,
   into **Pairing code** and click **Join**. The Mac joins as soon as the
   code reaches its folder.

> [!only mac]
> Until this Mac links, the folder steps are under the **iCloud** row, below
> "Or sync through a folder instead of iCloud.".
