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
4. Désactivez tout VPN ou proxy : sous Windows, l’un comme l’autre
   contourne Posato.
5. Fermez le navigateur et rouvrez le site. Une connexion déjà ouverte au
   début de la pause reste ouverte.

> [!only windows]
> Posato ne met les sites en pause que pour le compte Windows qui l’a
> installé. Un navigateur qui utilise son propre DNS over HTTPS peut tout
> de même atteindre un sous-domaine, et si Windows lui-même utilise DNS
> over HTTPS, Posato ne bloque que les adresses qu’il connaît. Un site qui
> change d’adresses peut s’ouvrir pendant environ une minute au plus. Il
> n’y a pas de page de pause.
