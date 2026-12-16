---
title: Der Systemdienst von Posato
summary: Was der Pausendienst von Posato unter Linux tut, wie er installiert wird und wie du ihn wieder entfernst.
---

Unter Linux übernimmt ein kleiner Systemdienst namens `posato-helper` das
Pausieren. Posato installiert ihn einmal während der Ersteinrichtung, mit
deinem Passwort. Anfragen an ihn können nur dein Benutzerkonto und das
System senden.

Während eine Pause läuft, trägt der Dienst die pausierten Websites in
`/etc/hosts` ein, beantwortet Namensabfragen für sie und ihre Subdomains
mit einer Adresse, die ins Leere führt, und beendet die pausierten Apps,
die du ausgewählt hast. Sichere deine Arbeit in diesen Apps also vorher.
Wenn die Pause endet, macht der Dienst all das rückgängig, auch wenn
Posato dann schon geschlossen ist, und über einen Neustart des Computers
hinweg behält er die Pause bei.

Nichts, was der Dienst verarbeitet, verlässt deinen Computer. Wenn du das
Paket von Posato entfernst, wird der Dienst entfernt, und `/etc/hosts` und
deine Namensauflösung werden wiederhergestellt.
