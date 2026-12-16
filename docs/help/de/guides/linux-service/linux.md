1. Öffne Posato. Klicke beim Schritt zum Zugriff in der Ersteinrichtung
   auf **Pausieren auf diesem Computer erlauben**.
2. Gib im Dialog des Desktops dein Passwort ein. Posato zeigt
   „Pausierdienst wird installiert …“ und dann „Pausendienst installiert“.
3. Setze die Ersteinrichtung fort.

Hast du den Passwortdialog geschlossen, meldet Posato „Der Pausendienst
wurde nicht installiert.“ Klicke erneut auf **Pausieren auf diesem
Computer erlauben**. Hast du den Schritt übersprungen, fragt Posato nach
dem Passwort, wenn du deine erste Pause startest.

Ob der Dienst läuft, prüfst du in einem Terminal mit
`systemctl is-active posato-helper`. Die Ausgabe lautet `active`.

Eine App, deren Eintrag im Anwendungsmenü ein Skript, einen Interpreter
oder Flatpak startet, lässt sich nicht pausieren.
