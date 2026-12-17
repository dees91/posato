---
title: "Posato 1.9: ein Tageslimit für Websites"
description: Gib einer Website während einer Pause ein paar Minuten am Tag, pausiere ihre Subdomains auf jedem System und erfahre auf dem iPhone, wenn auf deinem Mac eine Pause beginnt.
version: "1.9"
date: 2026-12-17
---

Mit Posato 1.9 kann eine Website während einer Pause für ein paar Minuten
öffnen, bis zu einem Limit, das du für den Tag festlegst. Eine pausierte
Website umfasst jetzt auf jedem System ihre Subdomains, und ein iPhone
erfährt von einer Pause, die auf einem anderen Apple-Gerät beginnt, auch
wenn Posato geschlossen ist.

![Die Sitzung auf einem Mac während einer Pause, mit example.com unter Tageslimit und der Wahl zwischen 5, 10 und 15 Minuten](screen:mac/session-daily-limit)

Aktualisiere Posato auf allen deinen Geräten. Ein Gerät mit Posato 1.8
synchronisiert nicht mehr, sobald ein anderes Gerät ein Tageslimit festlegt
oder ein Zeitfenster öffnet. Es zeigt dann **Synchronisierung braucht
Aufmerksamkeit** und hält die Website pausiert. Ein Gerät mit 1.7 oder älter
kann keine Änderungen mehr empfangen, nachdem ein Gerät mit 1.9
synchronisiert hat.

## Ein Tageslimit für eine Website

Gib einer Website in einem Pausenset ein Tageslimit von 15, 30 oder 45
Minuten, 1 Stunde oder 2 Stunden. Während einer Pause führt die Sitzung die
Website unter **Tageslimit** auf, und du öffnest sie jeweils für 5, 10 oder
15 Minuten. Das ganze Zeitfenster zählt, sobald es sich öffnet, auch wenn du
die Website früher schließt, und das Kontingent erneuert sich um
Mitternacht.

![Das Menü von example.com in einem Pausenset auf einem Mac, mit Tageslimit unter Kurz öffnen](screen:mac/row-menu)

![Die Auswahl des Tageslimits für example.com auf einem iPhone, von 15 Minuten bis 2 Stunden](screen:iphone/limit-dialog)

Deine Geräte teilen sich ein Kontingent. Ein Zeitfenster, das du auf dem
Telefon öffnest, öffnet die Website auch auf deinen anderen Geräten, sobald
sie synchronisieren, und die Minuten sind auf allen verbraucht. Eine Website
hat entweder ein Tageslimit oder eine Regel **Kurz öffnen**, nie beides. Auf
einem Mac beendet **Jetzt schließen** ein Zeitfenster vorzeitig, und die
Pausenseite im Browser zeigt die Minuten, die heute noch übrig sind.

Die Anleitung [Einer Website ein Tageslimit geben](guide:daily-limit) zeigt
jeden Schritt auf deinem System, und die [Grenzen](/de/limits/) sagen, wie
schnell eine Website wieder schließt, wenn ein Zeitfenster endet.

## Auch Subdomains werden pausiert

Eine pausierte Website umfasst jetzt auf dem Mac, unter Android, Linux und
Windows ihren `www`-Namen und alle ihre Subdomains, wie es auf dem iPhone
schon der Fall war. Wer `example.com` pausiert, pausiert auch
`news.example.com`. Eine Subdomain, die du einträgst, umfasst nie ihre
übergeordnete Domain, und ein Name, der nur gleich endet, etwa
`notexample.com`, fällt nicht unter die Pause. Unter Windows kann eine
Website, die eine Adresse mit einer pausierten teilt, trotzdem mit ihr
blockiert werden.

![Ein Browser unter Android zeigt, dass news.example.com pausiert ist, obwohl das Pausenset nur example.com enthält](screen:android/subdomain-paused)

Unter Linux und Windows beantwortet der Dienst von Posato während einer
Pause jetzt die Namensabfragen des Computers. Eine pausierte Website erhält
eine Adresse, die ins Leere führt, und jeder andere Name geht weiter an die
DNS-Server, die der Computer schon nutzt. Der Dienst vergleicht jeden Namen
nur mit der Pause und speichert keinen davon. Stoppt der Dienst, werden
Namen weiter aufgelöst, sodass ein gestoppter Dienst dich nie vom Netz
abschneidet. Die [Grenzen](/de/limits/) nennen die Konfigurationen, in
denen Subdomains nicht blockiert werden.

## Eine Mitteilung auf dem iPhone, wenn anderswo eine Pause beginnt

Wenn du auf deinem Mac oder einem anderen Apple-Gerät eine Pause startest
oder vorzeitig beendest, kann dein iPhone innerhalb von etwa einer Minute
eine Mitteilung zeigen, auch wenn Posato im Hintergrund läuft oder
geschlossen ist. Das gilt für Geräte, die über iCloud synchronisieren, wenn
**Mitteilungen zu Pausen** eingeschaltet ist. Geplante Pausen senden keine
Mitteilung. Die Mitteilung ist allgemein gehalten und nennt kein Pausenset,
keine Website und kein Gerät, und wenn du Posato öffnest, wird die Änderung
übernommen.

![Die Mitteilung auf einem iPhone, dass auf einem anderen Gerät eine Pause begonnen hat](screen:iphone/pause-notice)

## Stabilere Pausen auf dem Mac

Wenn du die Websites einer laufenden Pause auf dem Mac änderst, tauscht
Posato die Liste jetzt direkt aus. Vorher leerte es sie zuerst, und für
einen Bruchteil einer Sekunde konnte eine pausierte Website laden.

## Hilfe auf posato.app

Mit dieser Version kommt auch die [Hilfe](help:) auf posato.app:
Anleitungen mit den Schritten für jedes System und Antworten auf häufige
Fragen.
