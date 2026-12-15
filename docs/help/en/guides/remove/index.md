---
title: Remove Posato
summary: Uninstall Posato from a device, with what it takes with it and what stays.
topic: installation-and-permissions
order: 3
related: [remove-workspace, install]
---

Posato can always be removed. How you remove it, and what it leaves
behind, depends on the system. On a Mac, Posato first removes its
background helper from inside the app, because macOS does not run any
cleanup when you move an app to the Trash. On Linux and Windows, removing
the package also removes the pausing service and clears a pause that is
running.

On a Mac, Linux, and Windows, your pause sets, sessions, and settings stay
in Posato's data folder after removal, until you delete that folder.

Removing Posato from one device does not touch your other devices or your
synced data. If you sync, your devices' changes stay in iCloud or in the
sync folder until you choose **Remove workspace**. To delete them, remove
the workspace before you remove Posato, as
[Remove a workspace](guide:remove-workspace) describes.
