---
title: A website still opens during a pause
summary: Find out why a website opens during a pause, and what you can change.
topic: troubleshooting
order: 1
related: [add-websites, open-briefly, daily-limit]
---

Posato pauses a website only on a device where a pause is running, and
only if the website is in the pause set that pause uses. A website with a
rule to open briefly, or with a daily-limit window you opened, opens during
a pause on purpose until its time is up.

Each system blocks websites its own way, and each way has gaps Posato
cannot close. On a Mac, Posato blocks Safari and Google Chrome; other
browsers, a visit by IP address, and iCloud Private Relay get around it,
and a pause does not start blocking while a VPN or a manual proxy is on.
On Android, a local VPN answers the website's name lookups, and another
VPN, strict Private DNS, or a browser with its own DNS over HTTPS gets
around it. On Linux and Windows, Posato gives the website, its `www` name,
and its subdomains no usable address; a browser with its own DNS over
HTTPS can still reach a subdomain, and a visit by IP address on Linux, or
a VPN or a proxy on Windows, gets around it. A page that was already open
or kept by the browser can stay on screen.

Posato adds friction, not a lock: you can always end a pause early or
remove Posato. The steps for your system show what to check.
