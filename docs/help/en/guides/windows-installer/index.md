---
title: The installer warning and Smart App Control
summary: Get past the SmartScreen warning when you install Posato on Windows, and why Smart App Control blocks it.
topic: installation-and-permissions
order: 11
related: [install, update, remove]
---

Posato's Windows installer is not signed yet. Windows SmartScreen
therefore warns before it runs, and you can choose to run it anyway. With
Smart App Control on, Windows blocks unsigned installers outright, and
Posato cannot be installed until its packages are signed.

The installer needs an administrator's approval once, because it also sets
up the service that pauses websites and apps. That service runs for the
Windows account that installed Posato, and only that account's websites
and apps are paused. Uninstalling Posato removes the service again.
