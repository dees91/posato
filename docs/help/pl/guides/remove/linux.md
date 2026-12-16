1. Jeśli korzystasz z synchronizacji i chcesz też skasować
   synchronizowane dane, najpierw usuń przestrzeń, jak opisuje przewodnik
   [Usuń przestrzeń](guide:remove-workspace).
2. W terminalu uruchom `sudo apt remove posato` i wpisz hasło. To polecenie
   usuwa usługę wstrzymywania, przywraca `/etc/hosts` i ustawienia
   rozwiązywania nazw, zdejmuje trwającą pauzę i usuwa wpis **Otwieraj
   Posato przy logowaniu**.
3. Żeby skasować też swoje dane, usuń folder `Posato` z
   `~/.local/share`.
