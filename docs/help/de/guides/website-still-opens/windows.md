1. Öffne **Sitzung** und prüfe, ob auf diesem Computer eine Pause läuft. Hast du sie
   auf einem anderen Gerät gestartet und sie ist hier nicht angekommen,
   lies [Eine Pause ist auf einem anderen Gerät nicht angekommen](guide:pause-not-reached).
2. Öffne **Pausensets** und das Set, das die Pause verwendet, und prüfe,
   ob die Website darin ist. Eine Website, die du während einer Pause
   hinzufügst, wird sofort pausiert, außer dieses Gerät pausiert schon so
   viele, wie es kann. Dann öffnet sie sich weiter, bis Platz frei ist.
3. Prüfe, ob die Website keine Regel zum kurzen Öffnen hat und in
   **Sitzung** kein Zeitfenster ihres Tageslimits offen ist.
4. Schalte ein VPN oder einen Proxy aus, denn unter Windows umgehen beide
   Posato.
5. Schließe den Browser und öffne die Website erneut. Eine Verbindung, die
   beim Start der Pause schon offen war, bleibt offen.

> [!only windows]
> Posato pausiert Websites nur für das Windows-Konto, mit dem es
> installiert wurde. Ein Browser mit eigenem DNS über HTTPS erreicht
> trotzdem eine Subdomain, und nutzt Windows selbst DNS über HTTPS,
> blockiert Posato nur die Adressen, die es kennt. Eine Website, die auf
> neue Adressen umzieht, kann sich bis zu etwa einer Minute lang öffnen. Es
> gibt keine Pausenseite.
