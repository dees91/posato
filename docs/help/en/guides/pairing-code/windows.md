---
screens:
  - id: add-device
    setup:
      - flow folder link --path C:\Users\Public --clear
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
      - flow folder link --path C:\Users\Public --clear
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

To add another device from this computer, once it is in the workspace:

1. Open **Session** and click **Folder sync**, then **Add a device** {1}.

   ![Folder sync with Add a device](screen:add-device)

2. The pairing code window shows a QR code and the code. Click **Copy
   link** to copy the link, or type the code from this screen on the other
   device.

   ![The pairing code with its QR code, Copy link, and Done](screen:code)

3. Once the other device has joined, click **Done** {2}.

To add this computer to a workspace:

4. Open **Session** and click **Folder sync**, then choose your copy of
   the same folder in **Folder path** and click **Use this folder**.
5. Under "Type the pairing code", paste the copied link, or type the code,
   into **Pairing code** and click **Join**. The computer joins as soon as
   the code reaches its folder.

> [!only windows]
> Windows opens no Posato links. Paste the whole link into **Pairing
> code**; Posato takes the code from it.
