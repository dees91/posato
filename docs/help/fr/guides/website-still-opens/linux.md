1. Ouvrez **Session** et vérifiez qu’une pause est en cours sur cet ordinateur. Si
   vous l’avez lancée sur un autre appareil et qu’elle n’apparaît pas ici,
   consultez [Une pause n’a pas atteint un autre
   appareil](guide:pause-not-reached).
2. Ouvrez **Ensembles** et l’ensemble qu’utilise la pause, et vérifiez que
   le site s’y trouve. Un site ajouté pendant une pause est mis en pause
   aussitôt, sauf si cet appareil en met déjà en pause autant qu’il peut.
   Il s’ouvre alors encore tant qu’il n’y a pas de place.
3. Vérifiez que le site n’a ni règle pour s’ouvrir brièvement, ni fenêtre
   de limite quotidienne ouverte dans **Session**.
4. Désactivez le DNS sécurisé, ou DNS over HTTPS, dans votre navigateur.
   S’il est activé, le navigateur peut encore atteindre les sous-domaines
   du site.
5. Fermez le navigateur et rouvrez le site.

> [!only linux]
> Posato bloque le site, son nom `www` et ses sous-domaines. Si
> l’ordinateur ne résout pas les noms par `systemd-resolved`, ou s’il
> utilise DNS over TLS, un DNSSEC strict, un VPN qui gère tous les noms ou
> un serveur DNS défini seulement pour certains domaines, Posato ne bloque
> que le site et son nom `www`. Une visite par l’adresse du site ou par un
> autre de ses noms n’est pas bloquée, et il n’y a pas de page de pause.
