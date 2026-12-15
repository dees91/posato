---
title: Un site s’ouvre encore pendant une pause
summary: Comprenez pourquoi un site s’ouvre pendant une pause, et ce que vous pouvez changer.
---

Posato ne met un site en pause que sur un appareil où une pause est en
cours, et seulement si le site fait partie de l’ensemble de pause qu’elle
utilise. Un site qui a une règle pour s’ouvrir brièvement, ou une fenêtre
de limite quotidienne que vous avez ouverte, s’ouvre volontairement
pendant une pause jusqu’à la fin de son temps.

Chaque système bloque les sites à sa façon, et chaque méthode a des
failles que Posato ne peut pas combler. Sur un Mac, Posato bloque Safari
et Google Chrome. Les autres navigateurs, une visite par adresse IP et
Relais privé iCloud le contournent, et une pause ne commence pas à bloquer
tant qu’un VPN ou un proxy manuel est actif. Sur Android, un VPN local
répond aux recherches de noms du site, et un autre VPN, un DNS privé
strict ou un navigateur qui utilise son propre DNS over HTTPS le
contournent. Sur Linux et Windows, Posato ne donne aucune adresse
utilisable au site, à son nom `www` et à ses sous-domaines. Un navigateur
qui utilise son propre DNS over HTTPS peut tout de même atteindre un
sous-domaine, et une visite par adresse IP sous Linux, ou un VPN ou un
proxy sous Windows, le contournent. Une page déjà ouverte ou gardée en
mémoire par le navigateur peut rester affichée.

Posato ajoute un frein, pas un verrou : vous pouvez toujours arrêter une
pause plus tôt ou supprimer Posato. Les étapes de votre système indiquent
quoi vérifier.
