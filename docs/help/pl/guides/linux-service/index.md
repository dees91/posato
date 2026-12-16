---
title: Usługa systemowa Posato
summary: Co robi usługa wstrzymywania Posato na Linuxie, jak się ją instaluje i jak się ją usuwa.
---

Na Linuxie wstrzymywaniem zajmuje się niewielka usługa systemowa o nazwie
`posato-helper`. Posato instaluje ją raz, po podaniu hasła, przy pierwszym
uruchomieniu. Wysyłać do niej polecenia mogą tylko twoje konto użytkownika
i system.

W trakcie pauzy usługa dopisuje wstrzymane strony do `/etc/hosts`,
odpowiada na zapytania o nie i ich subdomeny adresem, który nigdzie nie
prowadzi, i zamyka wybrane wstrzymane aplikacje, więc najpierw zapisz w
nich swoją pracę. Gdy pauza się kończy, usługa cofa to wszystko, nawet
jeśli Posato jest już wtedy zamknięte, a po ponownym uruchomieniu
komputera pauza nadal trwa.

Nic z tego, czym zajmuje się usługa, nie opuszcza twojego komputera.
Usunięcie pakietu Posato usuwa usługę i przywraca `/etc/hosts` oraz
ustawienia rozwiązywania nazw.
