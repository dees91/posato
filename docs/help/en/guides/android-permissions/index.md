---
title: Allow the VPN, notifications, usage access, display over other apps, and exact alarms
summary: Give Posato the Android permissions it needs to pause websites and apps.
topic: installation-and-permissions
order: 12
related: [set-up, choose-apps, website-still-opens]
---

On Android, Posato needs five permissions, each given in Android's own
settings. Without them, blocking or schedules may not run.

- **VPN.** During a pause with websites, Posato runs a local VPN that
  carries only name lookups and answers paused websites itself. No other
  traffic goes through it, and no lookup is kept.
- **Usage access.** During a pause with apps, Posato checks which app is in
  front, so it can cover a paused app. It keeps only that app, in memory.
- **Display over other apps**, to show the pause screen over a paused app.
- **Notifications** and **exact alarms**, so pauses and schedules start and
  end on time while Posato is closed. A silent notification shows while
  Posato keeps them running.
