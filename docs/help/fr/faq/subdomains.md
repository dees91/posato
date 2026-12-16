---
question: Un site en pause couvre-t-il ses sous-domaines ?
---

Oui : ajouter example.com met aussi en pause www.example.com et tous les
autres sous-domaines, comme news.example.com. Un sous-domaine ajouté seul ne
met pas en pause le site dont il dépend.

> [!only linux]
> Un navigateur qui utilise son propre DNS over HTTPS peut encore ouvrir un
> sous-domaine. Et si cet ordinateur ne résout pas les noms avec
> systemd-resolved, seuls le site et son nom www sont en pause.

> [!only windows]
> Un navigateur qui utilise son propre DNS over HTTPS peut encore ouvrir un
> sous-domaine.
