---
title: Strona nadal otwiera się w trakcie pauzy
summary: Sprawdź, dlaczego strona otwiera się w trakcie pauzy i co możesz zmienić.
---

Posato wstrzymuje stronę tylko na urządzeniu, na którym trwa pauza, i tylko
wtedy, gdy strona jest w zestawie tej pauzy. Strona z regułą otwierania na
chwilę albo z otwartym przez ciebie oknem dziennego limitu otwiera się w
trakcie pauzy celowo, dopóki nie minie jej czas.

Każdy system blokuje strony po swojemu i w każdym zostają luki, których
Posato nie zamknie. Na Macu Posato blokuje Safari i Google Chrome. Inne
przeglądarki, wejście przez adres IP i iCloud Private Relay je
omijają, a pauza nie zaczyna blokować, gdy włączona jest sieć VPN albo
ręcznie ustawione proxy. Na Androidzie lokalna sieć VPN odpowiada na
zapytania o nazwę strony, a omija ją inna sieć VPN, ścisły Prywatny DNS albo
przeglądarka z własnym DNS przez HTTPS. Na Linuxie i Windows Posato nie
daje stronie, jej nazwie z `www` ani jej subdomenom żadnego działającego
adresu. Przeglądarka z własnym DNS przez HTTPS może jednak dotrzeć do
subdomeny, a blokadę omija wejście przez adres IP na Linuxie albo sieć VPN
lub proxy na Windows. Strona, która była już otwarta albo którą
przeglądarka zachowała, może zostać na ekranie.

Posato utrudnia, ale nie zamyka na klucz: zawsze możesz zakończyć pauzę
wcześniej albo usunąć Posato. Kroki dla twojego systemu pokazują, co
sprawdzić.
