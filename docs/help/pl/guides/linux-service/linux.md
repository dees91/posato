1. Otwórz Posato. W kroku z dostępem przy pierwszym uruchomieniu kliknij
   **Zezwól na wstrzymywanie na tym komputerze**.
2. Wpisz hasło w oknie, które pokaże pulpit. Posato pokaże "Instalowanie
   usługi wstrzymywania…", a potem "Usługa wstrzymywania jest
   zainstalowana".
3. Kontynuuj pierwsze uruchomienie.

Jeśli okno z hasłem zostanie zamknięte, Posato pokaże "Usługa
wstrzymywania nie została zainstalowana.". Kliknij wtedy ponownie
**Zezwól na wstrzymywanie na tym komputerze**. Jeśli ten krok został
pominięty, Posato poprosi o hasło przy pierwszej pauzie.

Żeby sprawdzić, czy usługa działa, uruchom w terminalu
`systemctl is-active posato-helper`. Polecenie wypisze `active`.

Nie da się wstrzymać aplikacji, której wpis w menu aplikacji uruchamia
skrypt, interpreter albo Flatpak.
