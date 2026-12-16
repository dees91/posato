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
4. Turn off secure DNS, or DNS over HTTPS, in your browser. With it on,
   the browser can still reach the website's subdomains.
5. Close the browser and open the website again.

> [!only linux]
> Posato blocks the website, its `www` name, and its subdomains. If the
> computer does not look up names through `systemd-resolved`, or uses DNS
> over TLS, strict DNSSEC, a VPN that handles every name, or a DNS server
> set only for some domains, Posato blocks only the website and its `www`
> name. A visit by the site's address or another of its names is not
> blocked, and there is no pause page.
