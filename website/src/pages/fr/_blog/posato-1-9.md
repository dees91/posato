---
title: "Posato 1.9 : une limite quotidienne pour les sites web"
description: Accordez à un site quelques minutes par jour pendant une pause, bloquez ses sous-domaines sur chaque système, et soyez prévenu sur votre iPhone quand une pause commence sur votre Mac.
version: "1.9"
date: 2026-12-17
---

Avec Posato 1.9, un site peut s’ouvrir quelques minutes pendant une pause,
dans la limite que vous fixez pour la journée. Un site en pause couvre
désormais ses sous-domaines sur chaque système, et un iPhone est prévenu
d’une pause lancée sur un autre appareil Apple, même quand Posato est fermé.

![L’écran Session sur un Mac pendant une pause, avec example.com sous Limite quotidienne et le choix entre 5, 10 et 15 minutes](screen:mac/session-daily-limit)

Mettez Posato à jour sur tous vos appareils. Un appareil resté sur Posato
1.8 cesse de se synchroniser dès qu’un autre appareil fixe une limite
quotidienne ou ouvre une fenêtre. Il affiche alors **La synchronisation
demande votre attention** et garde le site en pause. Un appareil en 1.7 ou
antérieure peut cesser de recevoir les modifications après la
synchronisation d’un appareil en 1.9.

## Une limite quotidienne pour un site

Dans un ensemble, donnez à un site une limite quotidienne de 15, 30 ou 45
minutes, 1 heure ou 2 heures. Pendant une pause, l’écran Session affiche le
site sous **Limite quotidienne**, et vous l’ouvrez pour 5, 10 ou 15 minutes
à la fois. La fenêtre compte en entier dès qu’elle s’ouvre, même si vous
fermez le site plus tôt, et le total se renouvelle à minuit.

![Le menu d’example.com dans un ensemble sur un Mac, avec Limite quotidienne sous Ouvrir brièvement](screen:mac/row-menu)

![Le choix de la limite quotidienne d’example.com sur un iPhone, de 15 minutes à 2 heures](screen:iphone/limit-dialog)

Vos appareils partagent un seul total. Une fenêtre ouverte sur votre
téléphone ouvre aussi le site sur vos autres appareils une fois qu’ils se
sont synchronisés, et les minutes sont décomptées partout. Un site a soit
une limite quotidienne, soit une règle **Ouvrir brièvement**, jamais les
deux. Sur un Mac, **Fermer maintenant** met fin à une fenêtre plus tôt, et
la page de pause du navigateur indique les minutes qui restent aujourd’hui.

Le guide [Donner une limite quotidienne à un site](guide:daily-limit)
montre chaque étape sur votre système, et les [limites](/fr/limits/)
indiquent à quelle vitesse un site se referme à la fin d’une fenêtre.

## Les sous-domaines sont aussi en pause

Un site en pause couvre désormais son nom `www` et tous ses sous-domaines
sur Mac, Android, Linux et Windows, comme c’était déjà le cas sur iPhone.
Mettre `example.com` en pause met aussi `news.example.com` en pause. Un
sous-domaine que vous ajoutez ne couvre jamais son domaine parent, et un nom
qui se termine seulement de la même façon, comme `notexample.com`, n’est pas
concerné par la pause. Sur Windows, un site qui partage une adresse avec un
site en pause peut tout de même être bloqué avec lui.

![Un navigateur sur Android indique que news.example.com est en pause, alors que l’ensemble ne contient qu’example.com](screen:android/subdomain-paused)

Sur Linux et Windows, le service de Posato répond désormais lui-même aux
requêtes de noms de l’ordinateur pendant une pause. Un site en pause reçoit
une adresse qui ne mène nulle part, et tous les autres noms partent vers
les serveurs DNS que l’ordinateur utilise déjà. Le service se contente de
comparer chaque nom à la pause et n’en garde aucune trace. Si le service
s’arrête, les noms continuent d’être résolus : un service arrêté ne vous
coupe jamais du réseau. Les [limites](/fr/limits/) listent les
configurations où les sous-domaines ne sont pas bloqués.

## Une notification sur votre iPhone quand une pause commence ailleurs

Quand vous lancez une pause sur votre Mac ou un autre appareil Apple, ou
que vous l’arrêtez plus tôt, votre iPhone peut afficher une notification en
une minute environ, même quand Posato est en arrière-plan ou fermé. Cela
fonctionne pour les appareils synchronisés par iCloud, quand l’option
**Notifications de pause** est activée, et les pauses programmées n’envoient aucune
notification. Le texte est générique et ne nomme ni ensemble, ni site, ni
appareil, et l’ouverture de Posato applique le changement.

![La notification sur un iPhone indiquant qu’une pause a commencé sur un autre appareil](screen:iphone/pause-notice)

## Des pauses plus stables sur Mac

Quand vous modifiez les sites d’une pause en cours sur Mac, Posato remplace
désormais la liste sur place. Avant, il la vidait d’abord, ce qui laissait
une fraction de seconde pendant laquelle un site en pause pouvait se
charger.

## L’aide sur posato.app

Cette version apporte aussi l’[aide](help:) sur posato.app : des guides
avec les étapes pour chaque système, et des réponses aux questions
fréquentes.
