---
screens: []
---

1. If you sync and want your synced data deleted too, remove the
   workspace first, as [Remove a workspace](guide:remove-workspace)
   describes.
2. In a terminal, run `sudo apt remove posato` and enter your password.
   This removes the pausing service, restores `/etc/hosts` and your name
   lookups, clears a pause that is running, and removes the
   **Open Posato at login** entry.
3. To delete your data too, delete the `Posato` folder in
   `~/.local/share`.
