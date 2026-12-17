---
title: "Posato 1.9: dzienny limit dla stron"
description: Daj stronie kilka minut dziennie w czasie pauzy, blokuj jej subdomeny na każdym systemie i dowiedz się na iPhonie, że pauza ruszyła na Macu.
version: "1.9"
date: 2026-12-17
---

Posato 1.9 pozwala otworzyć stronę na kilka minut w czasie pauzy, do limitu
ustawionego na cały dzień. Wstrzymana strona obejmuje teraz swoje subdomeny
na każdym systemie, a iPhone dowiaduje się o pauzie włączonej na innym
urządzeniu Apple, nawet gdy Posato jest zamknięte.

![Sesja na Macu w czasie pauzy: example.com pod Dzienny limit, do otwarcia na 5, 10 albo 15 minut](screen:mac/session-daily-limit)

Zaktualizuj Posato na wszystkich urządzeniach. Urządzenie z Posato 1.8
przestaje się synchronizować, gdy inne urządzenie ustawi dzienny limit albo
otworzy stronę w ramach limitu, pokazuje **Synchronizacja wymaga uwagi** i
nadal blokuje tę stronę. Urządzenie z wersją 1.7 lub starszą może przestać
odbierać zmiany, gdy zsynchronizuje się urządzenie z wersją 1.9.

## Dzienny limit dla strony

W zestawie daj stronie dzienny limit: 15, 30 lub 45 minut, 1 godzinę albo 2
godziny. W czasie pauzy Sesja pokazuje tę stronę pod **Dzienny limit**, a Ty
otwierasz ją na 5, 10 albo 15 minut za każdym razem. Cały wybrany czas liczy
się od razu po otwarciu, nawet jeśli zamkniesz stronę wcześniej, a limit
odnawia się o północy.

![Menu strony example.com w zestawie na Macu, z pozycją Dzienny limit pod Otwieraj na chwilę](screen:mac/row-menu)

![Wybór dziennego limitu dla example.com na iPhonie, od 15 minut do 2 godzin](screen:iphone/limit-dialog)

Twoje urządzenia mają jeden wspólny limit. Strona otwarta na telefonie
otwiera się też na pozostałych urządzeniach, gdy się zsynchronizują, i
minuty znikają ze wszystkich. Strona ma albo dzienny limit, albo regułę
**Otwieraj na chwilę**, nigdy obie naraz. Na Macu **Zamknij teraz** zamyka
stronę przed czasem, a strona pauzy w przeglądarce pokazuje, ile minut
zostało na dziś.

Poradnik [Daj stronie dzienny limit](guide:daily-limit) pokazuje każdy krok
na Twoim systemie, a [Ograniczenia](/pl/limits/) mówią, jak szybko strona
znów się blokuje, gdy jej czas minie.

## Subdomeny też są wstrzymane

Wstrzymana strona obejmuje teraz swoją nazwę z `www` i wszystkie subdomeny
na Macu, Androidzie, Linuxie i Windows, tak jak już wcześniej na iPhonie.
Wstrzymanie `example.com` wstrzymuje też `news.example.com`. Dodana
subdomena nigdy nie obejmuje strony nadrzędnej, a nazwa, która tylko kończy
się tak samo, na przykład `notexample.com`, nie pasuje do pauzy. Na Windows
strona, która ma ten sam adres co wstrzymana, może zostać zablokowana razem
z nią.

![Przeglądarka na Androidzie pokazuje, że news.example.com jest wstrzymana, choć zestaw zawiera tylko example.com](screen:android/subdomain-paused)

Na Linuxie i Windows usługa Posato odpowiada teraz w czasie pauzy na
zapytania komputera o nazwy. Wstrzymana strona dostaje adres, który
prowadzi donikąd, a każda inna nazwa trafia dalej do serwerów DNS, których
komputer już używa. Usługa tylko porównuje każdą nazwę z pauzą i nie
zapisuje żadnych nazw. Gdy usługa przestanie działać, nazwy dalej się
rozwiązują, więc zatrzymana usługa nigdy nie odetnie Cię od sieci.
[Ograniczenia](/pl/limits/) wymieniają konfiguracje, w których subdomeny
nie są blokowane.

## Powiadomienie na iPhonie, gdy pauza rusza gdzie indziej

Gdy włączysz pauzę na Macu albo innym urządzeniu Apple albo zakończysz ją
wcześniej, iPhone może pokazać powiadomienie w ciągu mniej więcej minuty,
także gdy Posato działa w tle albo jest zamknięte. Działa to na
urządzeniach, które synchronizują się przez iCloud, przy włączonych
**Powiadomieniach o pauzie**, a pauzy z harmonogramu nie wysyłają
powiadomień. Treść jest ogólna i nie wymienia zestawu, strony ani
urządzenia, a otwarcie Posato wprowadza zmianę.

![Powiadomienie na iPhonie, że pauza ruszyła na innym urządzeniu](screen:iphone/pause-notice)

## Stabilniejsze pauzy na Macu

Gdy zmieniasz strony w trwającej pauzie na Macu, Posato podmienia teraz
listę od razu. Wcześniej najpierw ją czyściło, a przez ułamek sekundy
wstrzymana strona mogła się wtedy załadować.

## Pomoc na posato.app

To wydanie dodaje też [pomoc](help:) na posato.app: poradniki z krokami
dla każdego systemu i odpowiedzi na częste pytania.
