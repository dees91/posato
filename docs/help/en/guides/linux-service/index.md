---
title: The Posato system service
summary: What Posato's pausing service on Linux does, how it is installed, and how it goes.
topic: installation-and-permissions
order: 9
related: [install, remove, website-still-opens]
---

On Linux, a small system service named `posato-helper` does the pausing.
Posato installs it once, with your password, during the first run. Only
your user account and the system can send it requests.

While a pause runs, the service adds the paused websites to `/etc/hosts`,
answers name lookups for them and their subdomains with an address that
leads nowhere, and ends the paused apps you chose, so save your work in
them first. It removes all of this when the pause ends, even if Posato is
closed by then, and it keeps the pause through a restart of the computer.

Nothing the service handles leaves your computer. Removing the Posato
package removes the service and restores `/etc/hosts` and your name
lookups.
