1. Otwórz ekran **Sesja** i sprawdź, czy na tym komputerze trwa pauza. Jeśli
   pauza została rozpoczęta na innym urządzeniu i jej tu nie ma, zobacz
   [Pauza nie dotarła na inne urządzenie](guide:pause-not-reached).
2. Otwórz **Zestawy** i zestaw, którego używa pauza, i sprawdź, czy jest w
   nim ta strona. Strona dodana w trakcie pauzy zostaje wstrzymana od razu,
   chyba że to urządzenie wstrzymuje już tyle stron, ile może. Wtedy
   otwiera się, dopóki nie zwolni się miejsce.
3. Sprawdź, czy strona nie ma reguły otwierania na chwilę ani otwartego
   okna dziennego limitu na ekranie **Sesja**.
4. Wyłącz sieć VPN albo proxy, bo na Windows jedno i drugie omija Posato.
5. Zamknij przeglądarkę i otwórz stronę ponownie. Połączenie otwarte w
   chwili rozpoczęcia pauzy pozostaje otwarte.

> [!only windows]
> Posato wstrzymuje strony tylko dla konta Windows, z którego zostało
> zainstalowane. Przeglądarka z własnym DNS przez HTTPS nadal może dotrzeć
> do subdomeny, a jeśli sam Windows używa DNS przez HTTPS, Posato blokuje
> tylko adresy, które zna. Strona, która przenosi się pod nowe adresy, może
> się otwierać mniej więcej przez minutę. Nie ma strony pauzy.
