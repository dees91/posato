---
title: Die Warnung beim Installieren und die Intelligente App-Steuerung
summary: Komm unter Windows an der SmartScreen-Warnung vorbei, wenn du Posato installierst, und erfahre, warum die Intelligente App-Steuerung es blockiert.
---

Das Installationsprogramm von Posato für Windows ist noch nicht signiert.
Deshalb warnt Windows SmartScreen vor dem Start, und du kannst es
trotzdem ausführen. Ist die Intelligente App-Steuerung aktiviert,
blockiert Windows nicht signierte Installationsprogramme vollständig, und
Posato lässt sich erst installieren, wenn seine Pakete signiert sind.

Das Installationsprogramm braucht einmal die Erlaubnis eines
Administrators, weil es auch den Dienst einrichtet, der Websites und Apps
pausiert. Dieser Dienst läuft für das Windows-Konto, mit dem Posato
installiert wurde, und nur die Websites und Apps dieses Kontos werden
pausiert. Beim Deinstallieren von Posato wird der Dienst wieder entfernt.
