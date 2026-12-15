---
title: "Posato 1.8: Synchronisierung in Sekunden, auch mit langem Verlauf"
description: Änderungen kommen in Sekunden auf deinen anderen Geräten an, ein langer Verlauf bremst die Synchronisierung nicht mehr, und jede Schaltfläche zeigt, dass sie arbeitet.
version: "1.8"
date: 2026-12-09
---

In Posato 1.8 geht es um die Synchronisierung. Ein Arbeitsbereich, den du
seit Monaten nutzt, synchronisiert jetzt so schnell wie ein neuer, und
Änderungen erreichen deine anderen Geräte in Sekunden statt in Minuten.

![Die Sitzung auf einem Mac nach Jetzt synchronisieren, mit der Meldung, dass dieses Gerät gerade fertig synchronisiert hat](screen:mac/sync-finished)

## Änderungen kommen in Sekunden an

Ein Gerät, auf dem Posato geöffnet ist, sucht etwa alle 10 Sekunden nach
Änderungen. Das gilt auch für einen Computer, auf dem Posato mit
geschlossenem Fenster weiterläuft, etwa einen Mac mit Posato in der
Menüleiste. Eine Änderung über iCloud kommt meist innerhalb von Sekunden
an, eine Änderung über einen Sync-Ordner meist wenige Sekunden, nachdem der
Ordnerdienst sie geliefert hat. Vor 1.8 konnte ein Mac mit geschlossenem
Fenster bis zu 30 Minuten warten, und ein iPhone mit geöffnetem Posato sah
eine Änderung erst, wenn du Posato erneut geöffnet hast.

Die Synchronisierung bleibt trotzdem ohne Garantie: Eine geschlossene App
oder ein Gerät im Ruhezustand holt später auf. Die [Grenzen](/de/limits/)
sagen, wann eine Änderung jedes System erreicht.

## Ein langer Verlauf bremst nicht mehr

Eine Änderung zu speichern oder zu empfangen dauert nicht mehr länger, je
größer der Verlauf wird. Jedes Gerät bewahrt eine kompakte Zusammenfassung
älterer Änderungen auf statt jeder einzelnen. Auch ein neues Gerät tritt
einem iCloud-Arbeitsbereich mit langem Verlauf viel schneller bei. In einem
Test auf einem iPhone dauerte der Beitritt zu einem Arbeitsbereich mit etwa
2.000 Änderungen weniger als 30 Sekunden, vorher mehr als 30 Minuten.

Bei langem Verlauf verbindet **Mit iCloud synchronisieren** einen Mac oder
ein iPhone jetzt mit einem Tippen, und **Arbeitsbereich entfernen** ist auf
dem iPhone mit einem Tippen erledigt. Bleibt die Verbindung auf halbem Weg
stehen, sagt dir Posato, dass du noch einmal **Mit iCloud synchronisieren**
wählen sollst. Die Anleitungen zum [Synchronisieren von iPhone und
Mac](guide:sync-iphone-and-mac) und zum [Entfernen eines
Arbeitsbereichs](guide:remove-workspace) führen durch beides.

![Die iCloud-Zeile in der Sitzung auf einem iPhone, verbunden mit einem Arbeitsbereich mit langem Verlauf](screen:iphone/sync-linked)

## Jede Schaltfläche zeigt, dass sie arbeitet

Auf jedem System zeigt eine Schaltfläche, solange ihre Aktion läuft, und
ignoriert ein zweites Tippen. Wenn etwas fehlschlägt, sagt Posato, was
schiefgegangen ist und was du als Nächstes tun kannst. **Jetzt
synchronisieren** meldet, wann die Synchronisierung fertig war oder warum
sie fehlschlug, und **Arbeitsbereich entfernen** bestätigt, dass der
Arbeitsbereich entfernt ist. Siehst du **Synchronisierung braucht
Aufmerksamkeit**, sagt dir die Anleitung [Synchronisierung braucht
Aufmerksamkeit](guide:sync-needs-attention), was zu tun ist.

![Jetzt synchronisieren auf einem Mac, während es läuft, mit einer Fortschrittsanzeige](screen:mac/sync-running)
