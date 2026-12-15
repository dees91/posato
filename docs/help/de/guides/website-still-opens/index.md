---
title: Eine Website öffnet sich während einer Pause
summary: Finde heraus, warum sich eine Website während einer Pause öffnet und was du ändern kannst.
---

Posato pausiert eine Website nur auf einem Gerät, auf dem eine Pause
läuft, und nur, wenn die Website im Pausenset dieser Pause ist. Eine
Website mit einer Regel zum kurzen Öffnen oder mit einem Zeitfenster ihres
Tageslimits, das du geöffnet hast, öffnet sich während einer Pause
absichtlich, bis ihre Zeit abgelaufen ist.

Jedes System blockiert Websites auf seine eigene Weise, und jede hat
Lücken, die Posato nicht schließen kann. Auf dem Mac blockiert Posato
Safari und Google Chrome. Andere Browser, der Aufruf über die IP-Adresse
und iCloud Privat-Relay umgehen das, und solange ein VPN oder ein manuell
eingerichteter Proxy aktiv ist, beginnt eine Pause nicht mit dem
Blockieren. Unter Android beantwortet ein lokales VPN die Namensabfragen
der Website; ein anderes VPN, ein strikt eingestelltes privates DNS oder
ein Browser mit eigenem DNS über HTTPS umgehen es. Unter Linux und Windows
gibt Posato der Website, ihrem `www`-Namen und ihren Subdomains keine
nutzbare Adresse. Ein Browser mit eigenem DNS über HTTPS erreicht trotzdem
eine Subdomain, und unter Linux umgeht der Aufruf über die IP-Adresse das
Blockieren, unter Windows ein VPN oder ein Proxy. Eine Seite, die schon
geöffnet war oder die der Browser gespeichert hat, kann auf dem Bildschirm
bleiben.

Posato baut eine Hürde auf, kein Schloss: Du kannst eine Pause jederzeit
vorzeitig beenden oder Posato entfernen. Die Schritte für dein System
zeigen, was du prüfen kannst.
