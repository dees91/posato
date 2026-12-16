1. Öffne **Sitzung** und prüfe, ob auf diesem Computer eine Pause läuft. Hast du sie
   auf einem anderen Gerät gestartet und sie ist hier nicht angekommen,
   lies [Eine Pause ist auf einem anderen Gerät nicht angekommen](guide:pause-not-reached).
2. Öffne **Pausensets** und das Set, das die Pause verwendet, und prüfe,
   ob die Website darin ist. Eine Website, die du während einer Pause
   hinzufügst, wird sofort pausiert, außer dieses Gerät pausiert schon so
   viele, wie es kann. Dann öffnet sie sich weiter, bis Platz frei ist.
3. Prüfe, ob die Website keine Regel zum kurzen Öffnen hat und in
   **Sitzung** kein Zeitfenster ihres Tageslimits offen ist.
4. Schalte sicheres DNS oder DNS über HTTPS in deinem Browser aus. Ist es
   an, erreicht der Browser die Subdomains der Website trotzdem.
5. Schließe den Browser und öffne die Website erneut.

> [!only linux]
> Posato blockiert die Website, ihren `www`-Namen und ihre Subdomains.
> Löst der Computer Namen nicht über `systemd-resolved` auf oder nutzt er
> DNS über TLS, striktes DNSSEC, ein VPN, das alle Namen übernimmt, oder
> einen DNS-Server, der nur für einige Domains eingestellt ist, blockiert
> Posato nur die Website und ihren `www`-Namen. Der Aufruf über die
> Adresse der Website oder einen anderen ihrer Namen wird nicht blockiert,
> und es gibt keine Pausenseite.
