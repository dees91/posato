---
screens:
  - id: sync-row
    setup:
      - flow folder link --path /Users/Shared --clear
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

1. Open Posato on this Mac.
2. In **Session**, click the **iCloud** row, or **Folder sync** if you sync
   through a folder, and click **Sync now** {1}.

   ![The sync options in Session, with Sync now](screen:sync-row)

3. Read the row. If it says **Sync needs attention**, follow
   [Sync needs attention](guide:sync-needs-attention). If this Mac is not
   linked, link it as [Sync an iPhone and a Mac](guide:sync-iphone-and-mac)
   or [Sync through a folder](guide:folder-sync) describes.
4. If the pause has arrived and Session shows "Restrictions not active on
   this Mac.", click **Resume restrictions**.
5. Make sure both devices have the newest version of Posato.

> [!only mac]
> A pause from another device can need you to open Posato and resume it
> before it blocks on this Mac. Without
> [the one-time setup](guide:mac-setup), resuming asks for an
> administrator's password.
