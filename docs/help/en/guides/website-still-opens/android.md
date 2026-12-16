---
screens: []
---

1. Open **Session** and check that a pause is running on this phone. If
   you started it on another device and it is not here, see
   [A pause did not reach another device](guide:pause-not-reached).
2. Open **Pause sets** and the set the pause uses, and check that the
   website is in it. A website you add during a pause is paused at once,
   unless this device already pauses as many as it can. It then still opens
   until there is room.
3. Check that the website has no rule to open briefly and no daily-limit
   window open in **Session**.
4. Turn off any other VPN. Posato blocks websites through a local VPN,
   and Android runs only one VPN at a time.
5. In Android's settings, set Private DNS to off or automatic, and turn
   off secure DNS in your browser if it has it. A strict Private DNS server
   or a browser's own DNS over HTTPS gets around Posato.
6. Close the tab and open the website again.

> [!only android]
> Posato needs all the permissions described in
> [Allow the VPN, notifications, usage access, display over other apps, and exact alarms](guide:android-permissions).
> There is no pause page: a paused website does not load.
