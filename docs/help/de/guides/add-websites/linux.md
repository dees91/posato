1. Öffne **Pausensets** und das Set.
2. Gib unter **Websites hinzufügen** eine Domain wie example.com ein und
   klicke auf **Hinzufügen** {1}. Um mehrere Websites hinzuzufügen, füge sie
   alle ein und klicke einmal auf **Hinzufügen**. Posato zeigt dann an, wie
   viele es hinzugefügt hat und wie viele schon in der Liste standen.

   ![Das Set Work mit dem Feld Websites hinzufügen und zwei Websites](screen:websites)

3. Jede Website bekommt eine eigene Zeile. Darunter zeigt Posato
   „Pausiert auch www.example.com“, und die Zeile deckt auch jede
   Subdomain der Website ab.
4. Um eine Website zu ändern, klicke auf ihre Zeile, bearbeite die Domain und
   klicke auf **Änderungen sichern**.
5. Um eine Website zu entfernen, klicke auf die Menütaste am Ende ihrer Zeile und wähle **Entfernen** {2}.

   ![Die Aktionen von example.com](screen:row-actions)

> [!only linux]
> Ein Browser mit eigenem DNS über HTTPS kann eine Subdomain weiterhin
> öffnen, die Website selbst und ihren www-Namen aber nicht. Löst dieser
> Computer Namen nicht über systemd-resolved auf oder nutzt er DNS über
> TLS, striktes DNSSEC oder ein VPN, das alle Namen übernimmt, pausiert
> Posato nur die Website und ihren www-Namen.
