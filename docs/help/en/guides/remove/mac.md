---
screens:
  - id: this-mac
    reach:
      - { action: tap, query: { id: session_title } }
      - { action: scrollTo, query: { id: mac_setup_row } }
      - { action: tap, query: { id: mac_setup_row } }
      - { action: scrollTo, query: { id: mac_setup_remove } }
      - { action: waitFor, state: exists, query: { id: mac_setup_remove } }
    gap: Both ids exist, but in a Mac guest the Remove from this Mac button sits below the window edge, and `scrollTo` cannot move the Session page there, since its wheel events leave the page where it is (`QUALITY-030`, ELEMENT_NOT_FOUND). Only the host's `vm scroll` moves it, and a guide's setup runs inside the guest.
    markers:
      - n: 1
        query: { id: mac_setup_remove }
---

1. If a pause is running, end it in **Session**. Posato cannot remove its
   helper during a pause.
2. If you sync and want your synced data deleted too, remove the
   workspace first, as [Remove a workspace](guide:remove-workspace)
   describes.
3. In **Session**, click the **This Mac** row to show its options.
4. Click **Remove from this Mac** {1}, then **Remove from this Mac** again
   to confirm. Posato restores your proxy settings, removes its
   administrator rules and the permission to start sessions without the
   password, and turns off its background helper.

   ![The This Mac options in Session, with Remove from this Mac](screen:this-mac)

5. When Posato says "The background helper is removed.", click
   Posato's icon in the menu bar, choose **Quit Posato**, and confirm with
   **Quit** if Posato asks.
6. Move Posato from your Applications folder to the Trash.
7. To delete your data too, delete the `Posato` folder in
   `Library/Application Support` in your home folder.

> [!only mac]
> If removal does not finish, Posato says why, for example that the helper
> needs background approval in System Settings first; do that and click
> **Remove from this Mac** again. If you already moved Posato to the Trash
> without these steps, install it again and remove it from this Mac.
