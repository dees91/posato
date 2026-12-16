1. Ouvrez **Session** et vérifiez qu’une pause est en cours sur ce téléphone. Si
   vous l’avez lancée sur un autre appareil et qu’elle n’apparaît pas ici,
   consultez [Une pause n’a pas atteint un autre
   appareil](guide:pause-not-reached).
2. Ouvrez **Ensembles** et l’ensemble qu’utilise la pause, et vérifiez que
   le site s’y trouve. Un site ajouté pendant une pause est mis en pause
   aussitôt, sauf si cet appareil en met déjà en pause autant qu’il peut.
   Il s’ouvre alors encore tant qu’il n’y a pas de place.
3. Vérifiez que le site n’a ni règle pour s’ouvrir brièvement, ni fenêtre
   de limite quotidienne ouverte dans **Session**.
4. Désactivez tout autre VPN. Posato bloque les sites par un VPN local, et
   Android ne fait fonctionner qu’un VPN à la fois.
5. Dans les paramètres d’Android, réglez le DNS privé sur Désactivé ou
   Automatique, et désactivez le DNS sécurisé de votre navigateur s’il en
   a un. Un serveur DNS privé strict ou le DNS over HTTPS propre à un
   navigateur contourne Posato.
6. Fermez l’onglet et rouvrez le site.

> [!only android]
> Posato a besoin de toutes les autorisations décrites dans
> [Autoriser le VPN, les notifications, l’accès aux données d’utilisation, la superposition à d’autres applis et les alarmes exactes](guide:android-permissions).
> Il n’y a pas de page de pause : un site en pause ne se charge pas.
