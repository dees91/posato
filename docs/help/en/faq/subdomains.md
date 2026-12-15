---
question: Does a paused website cover its subdomains?
topic: pause-sets-and-limits
order: 2
guide: add-websites
---

Yes: adding example.com also pauses www.example.com and every other
subdomain, such as news.example.com. A subdomain you add on its own does
not pause the website above it.

> [!only linux]
> A browser with its own DNS over HTTPS can still open a subdomain, and if
> this computer does not resolve names through systemd-resolved, only the
> website and its www name are paused.

> [!only windows]
> A browser with its own DNS over HTTPS can still open a subdomain.
