1. Otwórz **Zestawy** i wybrany zestaw.
2. W polu **Dodaj strony** wpisz domenę, na przykład example.com, i kliknij
   **Dodaj** {1}. Żeby dodać kilka stron, wklej je wszystkie i kliknij
   **Dodaj** raz. Posato pokaże wtedy, ile stron dodało, a ile już było na
   liście.

   ![Zestaw Work z polem Dodaj strony i dwiema stronami](screen:websites)

3. Każda strona dostaje własny wiersz. Pod nim Posato pokazuje "Wstrzymuje
   też www.example.com", a wiersz obejmuje także każdą subdomenę tej strony.
4. Żeby zmienić stronę, kliknij jej wiersz, popraw domenę i kliknij **Zapisz
   zmiany**.
5. Żeby usunąć stronę, kliknij przycisk menu na końcu jej wiersza i wybierz
   **Usuń** {2}.

   ![Działania dla example.com](screen:row-actions)

> [!only linux]
> Przeglądarka z własnym DNS over HTTPS nadal może otworzyć subdomenę, ale
> nie samą stronę ani jej wariant z www. Jeśli ten komputer nie rozwiązuje
> nazw przez systemd-resolved albo używa DNS over TLS, ścisłego DNSSEC lub
> sieci VPN, która obsługuje wszystkie nazwy, Posato wstrzymuje tylko samą
> stronę i jej wariant z www.
