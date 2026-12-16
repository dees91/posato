1. Wenn du synchronisierst und auch deine synchronisierten Daten löschen
   möchtest, entferne zuerst den Arbeitsbereich, wie unter
   [Einen Arbeitsbereich entfernen](guide:remove-workspace) beschrieben.
2. Führe in einem Terminal `sudo apt remove posato` aus und gib dein
   Passwort ein. Damit werden der Pausendienst entfernt, `/etc/hosts` und
   deine Namensauflösung wiederhergestellt, eine laufende Pause aufgehoben
   und der Eintrag **Posato bei der Anmeldung öffnen** entfernt.
3. Wenn du auch deine Daten löschen möchtest, lösche den Ordner `Posato`
   in `~/.local/share`.
