1. Öffne **Sitzung** und prüfe, ob auf diesem Smartphone eine Pause läuft. Hast du sie
   auf einem anderen Gerät gestartet und sie ist hier nicht angekommen,
   lies [Eine Pause ist auf einem anderen Gerät nicht angekommen](guide:pause-not-reached).
2. Öffne **Pausensets** und das Set, das die Pause verwendet, und prüfe,
   ob die Website darin ist. Eine Website, die du während einer Pause
   hinzufügst, wird sofort pausiert, außer dieses Gerät pausiert schon so
   viele, wie es kann. Dann öffnet sie sich weiter, bis Platz frei ist.
3. Prüfe, ob die Website keine Regel zum kurzen Öffnen hat und in
   **Sitzung** kein Zeitfenster ihres Tageslimits offen ist.
4. Schalte jedes andere VPN aus. Posato blockiert Websites über ein lokales
   VPN, und Android führt nur ein VPN gleichzeitig aus.
5. Stelle in den Einstellungen von Android das private DNS auf „Aus“ oder
   „Automatisch“ und schalte sicheres DNS in deinem Browser aus, falls er
   es hat. Ein strikt eingestellter Server für privates DNS oder das
   eigene DNS über HTTPS eines Browsers umgeht Posato.
6. Schließe den Tab und öffne die Website erneut.

> [!only android]
> Posato braucht alle Berechtigungen aus
> [VPN, Benachrichtigungen, Zugriff auf Nutzungsdaten, „Über anderen Apps einblenden“ und genaue Wecker erlauben](guide:android-permissions).
> Es gibt keine Pausenseite: Eine pausierte Website lädt nicht.
