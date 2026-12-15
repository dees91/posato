---
title: "Posato 1.8 : une synchronisation en quelques secondes, même avec un long historique"
description: Les modifications atteignent vos autres appareils en quelques secondes, un long historique ne ralentit plus la synchronisation, et chaque bouton montre qu’il travaille.
version: "1.8"
date: 2026-12-09
---

Posato 1.8 est consacré à la synchronisation. Un espace de travail utilisé
depuis des mois se synchronise désormais aussi vite qu’un nouveau, et les
modifications atteignent vos autres appareils en quelques secondes au lieu
de plusieurs minutes.

![L’écran Session sur un Mac après Synchroniser maintenant, qui indique que cet appareil vient de terminer sa synchronisation](screen:mac/sync-finished)

## Les modifications arrivent en quelques secondes

Un appareil sur lequel Posato est ouvert cherche des modifications environ
toutes les 10 secondes. C’est aussi le cas d’un ordinateur sur lequel
Posato reste actif fenêtre fermée, comme un Mac avec Posato dans la barre
des menus. Une modification passée par iCloud arrive en général en quelques
secondes, et une modification passée par un dossier de synchronisation
quelques secondes après que le service du dossier l’a livrée. Avant la 1.8,
un Mac fenêtre fermée pouvait attendre jusqu’à 30 minutes, et un iPhone
avec Posato ouvert ne voyait une modification qu’après avoir rouvert
Posato.

La synchronisation reste sans garantie : une app fermée ou un appareil en
veille rattrape son retard plus tard. Les [limites](/fr/limits/) indiquent
quand une modification atteint chaque système.

## Un long historique ne ralentit plus la synchronisation

Enregistrer ou recevoir une modification ne prend plus davantage de temps à
mesure que l’historique s’allonge, et chaque appareil garde un résumé compact des
anciennes modifications au lieu de chacune d’elles. Un nouvel appareil
rejoint aussi beaucoup plus vite un espace de travail iCloud au long
historique. Lors d’un test sur un iPhone, rejoindre un espace de travail
d’environ 2 000 modifications a pris moins de 30 secondes, contre plus de
30 minutes auparavant.

Avec un long historique, **Synchroniser avec iCloud** relie désormais un
Mac ou un iPhone en une seule pression, et **Supprimer l’espace de
travail** se termine en une seule pression sur un iPhone. Si la liaison
s’arrête en cours de route, Posato vous demande de choisir de nouveau
**Synchroniser avec iCloud**. Les guides pour [synchroniser un iPhone et un
Mac](guide:sync-iphone-and-mac) et pour [supprimer un espace de
travail](guide:remove-workspace) détaillent les deux.

![La ligne iCloud de l’écran Session sur un iPhone relié à un espace de travail au long historique](screen:iphone/sync-linked)

## Chaque bouton montre qu’il travaille

Sur chaque système, un bouton indique quand son action est en cours et
ignore une deuxième pression. Quand quelque chose échoue, Posato dit ce qui
s’est mal passé et quoi faire ensuite. **Synchroniser maintenant** indique
quand la synchronisation s’est terminée ou pourquoi elle a échoué, et
**Supprimer l’espace de travail** confirme que l’espace de travail a été
supprimé. Si vous voyez **La synchronisation demande votre attention**, le
guide [La synchronisation demande votre attention](guide:sync-needs-attention)
vous dit quoi faire.

![Synchroniser maintenant sur un Mac pendant son exécution, avec un indicateur d’activité](screen:mac/sync-running)
