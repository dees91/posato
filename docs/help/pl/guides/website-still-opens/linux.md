1. Otwórz ekran **Sesja** i sprawdź, czy na tym komputerze trwa pauza. Jeśli
   pauza została rozpoczęta na innym urządzeniu i jej tu nie ma, zobacz
   [Pauza nie dotarła na inne urządzenie](guide:pause-not-reached).
2. Otwórz **Zestawy** i zestaw, którego używa pauza, i sprawdź, czy jest w
   nim ta strona. Strona dodana w trakcie pauzy zostaje wstrzymana od razu,
   chyba że to urządzenie wstrzymuje już tyle stron, ile może. Wtedy
   otwiera się, dopóki nie zwolni się miejsce.
3. Sprawdź, czy strona nie ma reguły otwierania na chwilę ani otwartego
   okna dziennego limitu na ekranie **Sesja**.
4. Wyłącz w przeglądarce bezpieczny DNS, czyli DNS przez HTTPS. Gdy jest
   włączony, przeglądarka nadal może dotrzeć do subdomen strony.
5. Zamknij przeglądarkę i otwórz stronę ponownie.

> [!only linux]
> Posato blokuje stronę, jej nazwę z `www` i jej subdomeny. Jeśli komputer
> nie sprawdza nazw przez `systemd-resolved` albo używa DNS przez TLS,
> ścisłego DNSSEC, sieci VPN obsługującej wszystkie nazwy lub serwera DNS
> ustawionego tylko dla niektórych domen, Posato blokuje tylko stronę i jej
> nazwę z `www`. Wejście przez adres strony albo inną jej nazwę nie jest
> blokowane i nie ma strony pauzy.
