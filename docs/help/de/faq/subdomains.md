---
question: Umfasst eine pausierte Website auch ihre Subdomains?
---

Ja. Wenn du example.com hinzufügst, sind auch www.example.com und alle
anderen Subdomains pausiert, etwa news.example.com. Eine Subdomain, die du
einzeln hinzufügst, pausiert die übergeordnete Website nicht.

> [!only linux]
> Ein Browser mit eigenem DNS über HTTPS kann eine Subdomain trotzdem
> öffnen. Löst dieser Computer Namen nicht über systemd-resolved auf,
> sind nur die Website und ihr www-Name pausiert.

> [!only windows]
> Ein Browser mit eigenem DNS über HTTPS kann eine Subdomain trotzdem
> öffnen.
