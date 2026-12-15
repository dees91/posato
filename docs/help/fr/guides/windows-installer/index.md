---
title: L’avertissement du programme d’installation et le Contrôle intelligent des applications
summary: Passez l’avertissement SmartScreen à l’installation de Posato sur Windows, et comprenez pourquoi le Contrôle intelligent des applications la bloque.
---

Le programme d’installation de Posato pour Windows n’est pas encore
signé. Windows SmartScreen affiche donc un avertissement avant de le
lancer, et vous pouvez choisir de l’exécuter quand même. Si le Contrôle
intelligent des applications est activé, Windows bloque purement et
simplement les programmes d’installation non signés, et Posato ne pourra
pas être installé tant que ses paquets ne seront pas signés.

Le programme d’installation demande une seule fois l’accord d’un
administrateur, car il met aussi en place le service qui met en pause
les sites et les apps. Ce service fonctionne pour le compte Windows qui a
installé Posato, et seuls les sites et les apps de ce compte sont mis en
pause. Désinstaller Posato supprime aussi le service.
