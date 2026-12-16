---
screens:
  - id: icloud-row
    reach:
      - { action: tap, query: { id: session_title } }
      - { action: scrollTo, query: { id: session_sync_row } }
      - { action: tap, query: { id: session_sync_row } }
      - { action: scrollTo, query: { id: action_sync_with_icloud } }
      - { action: waitFor, state: exists, query: { id: action_sync_with_icloud } }
    markers:
      - n: 1
        query: { id: action_sync_with_icloud }
---

1. Check that this iPhone and your Mac are signed in to the same Apple
   Account with iCloud.
2. Open **Session** and tap **iCloud**. Until it is linked, the row
   says that it is not connected.
3. Tap **Sync with iCloud** {1}. Posato connects to iCloud and links this
   iPhone.

   ![The iCloud options on Session with Sync with iCloud](screen:icloud-row)

4. On your Mac, open **Session**, choose **iCloud**, and choose **Sync with
   iCloud** too.
5. A device that joins says it is waiting for the workspace key from your
   other device. If Apple asks you to approve iCloud Keychain, approve it,
   then choose **Check again** until the device is linked.
6. Once both are linked, the row shows when this iPhone last synced. **Sync
   now** syncs at once.
