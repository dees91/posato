---
screens:
  - id: add-device
    reach:
      - { action: tap, query: { id: session_title } }
    gap: The Folder sync row on Session has no id, and its label is translated, so no step opens it in every language. `QUALITY-029` gives it an id; the reach then scrolls to it, taps it, and waits for `sync_folder_add_device`. On an iPhone no setup command links a folder, since the folder is chosen in the Files picker, which no scenario drives yet.
    markers:
      - n: 1
        query: { id: sync_folder_add_device }
  - id: code
    reach:
      - { action: tap, query: { id: session_title } }
    gap: As for add-device; the reach then also taps `sync_folder_add_device` and waits for `sync_folder_code_done`.
    markers:
      - n: 2
        query: { id: sync_folder_code_done }
---

To add another device from this iPhone, once it is in the workspace:

1. Open **Session** and tap **Folder sync**, then **Add a device** {1}.

   ![Folder sync with Add a device](screen:add-device)

2. The pairing code window shows a QR code and the code. To send the link to
   your other device, tap **Share link**.

   ![The pairing code with its QR code, Share link, and Done](screen:code)

3. Once the other device has joined, tap **Done** {2}.

To add this iPhone to a workspace:

4. Open **Session** and tap **iCloud**, then under "Or sync through a
   folder instead of iCloud.", tap **Choose folder…** and choose your copy
   of the same folder.
5. Scan the QR code on the other device with this iPhone's camera, or open
   the link it shared: Posato fills in the code. You can also type the
   code under "or type the code" and tap **Join**. The iPhone joins as soon
   as the code reaches its folder.
