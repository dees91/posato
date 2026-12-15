---
screens: []
---

1. Open **Session** and check that a pause is running on this computer. If
   you started it on another device and it is not here, see
   [A pause did not reach another device](guide:pause-not-reached).
2. Open **Pause sets** and the set the pause uses, and check that the
   website is in it. A website you add during a pause is paused at once,
   unless this device already pauses as many as it can. It then still opens
   until there is room.
3. Check that the website has no rule to open briefly and no daily-limit
   window open in **Session**.
4. Turn off a VPN or a proxy, since both get around Posato on Windows.
5. Close the browser and open the website again. A connection that was
   open when the pause started stays open.

> [!only windows]
> Posato pauses websites only for the Windows account that installed it. A
> browser with its own DNS over HTTPS can still reach a subdomain, and if
> Windows itself uses DNS over HTTPS, Posato blocks only the addresses it
> knows. A site that moves to new addresses can open for up to about a
> minute. There is no pause page.
