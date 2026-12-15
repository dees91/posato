---
title: Le service système de Posato
summary: Ce que fait le service de pause de Posato sur Linux, comment il s’installe et comment il se retire.
---

Sur Linux, un petit service système nommé `posato-helper` se charge des
pauses. Posato l’installe une seule fois, avec votre mot de passe, au
premier lancement. Seuls votre compte utilisateur et le système peuvent
lui envoyer des demandes.

Pendant une pause, le service ajoute les sites en pause à `/etc/hosts`,
répond aux résolutions de noms de ces sites et de leurs sous-domaines par
une adresse qui ne mène nulle part, et ferme les apps en pause que vous
avez choisies : enregistrez donc d’abord votre travail dans ces apps. Il
retire tout cela à la fin de la pause, même si Posato est fermé entre-temps,
et il conserve la pause après un redémarrage de l’ordinateur.

Rien de ce que traite le service ne quitte votre ordinateur. Supprimer le
paquet Posato supprime le service et rétablit `/etc/hosts` et vos
résolutions de noms.
