---
title: "Posato 1.8: synchronizacja w kilka sekund, także przy długiej historii"
description: Zmiany docierają na inne urządzenia w ciągu kilku sekund, długa historia nie spowalnia już synchronizacji, a każdy przycisk pokazuje, że działa.
version: "1.8"
date: 2026-12-09
---

Posato 1.8 dotyczy synchronizacji. Przestrzeń używana od miesięcy
synchronizuje się teraz tak szybko jak nowa, a zmiany docierają na inne
urządzenia w ciągu kilku sekund, a nie minut.

![Sesja na Macu po Synchronizuj teraz z informacją, że to urządzenie właśnie skończyło synchronizację](screen:mac/sync-finished)

## Zmiany docierają w kilka sekund

Urządzenie z otwartym Posato sprawdza zmiany mniej więcej co 10 sekund. Tak
samo komputer, na którym Posato działa dalej po zamknięciu okna, na przykład
Mac z Posato na pasku menu. Zmiana przez iCloud dociera zwykle w ciągu kilku
sekund, a zmiana przez folder synchronizacji w kilka sekund od chwili, gdy
dostarczy ją usługa tego folderu. Przed wersją 1.8 Mac z zamkniętym oknem
mógł czekać do 30 minut, a iPhone z otwartym Posato widział zmianę dopiero
po ponownym otwarciu aplikacji.

Synchronizacja nadal działa w miarę możliwości: zamknięta aplikacja albo
uśpione urządzenie nadrobią zmiany później. [Ograniczenia](/pl/limits/)
podają, kiedy zmiana dociera do każdego systemu.

## Długa historia nie spowalnia synchronizacji

Zapisanie i odebranie zmiany nie trwa już dłużej, gdy historia rośnie, a
każde urządzenie trzyma zwięzłe podsumowanie starszych zmian zamiast każdej
z osobna. Nowe urządzenie dołącza też dużo szybciej do przestrzeni iCloud z
długą historią. W teście na iPhonie dołączenie do przestrzeni z około 2000
zmian zajęło mniej niż 30 sekund, a wcześniej ponad 30 minut.

Przy długiej historii **Synchronizuj z iCloud** łączy Maca albo iPhone'a
jednym naciśnięciem, a **Usuń przestrzeń** na iPhonie kończy się po jednym
naciśnięciu. Jeśli łączenie zatrzyma się w połowie, Posato podpowie, żeby
jeszcze raz wybrać **Synchronizuj z iCloud**. Oba kroki opisują poradniki o
[synchronizacji iPhone'a z Makiem](guide:sync-iphone-and-mac) i o
[usuwaniu przestrzeni](guide:remove-workspace).

![Wiersz iCloud w Sesji na iPhonie połączonym z przestrzenią o długiej historii](screen:iphone/sync-linked)

## Każdy przycisk pokazuje, że działa

Na każdym systemie przycisk pokazuje, że jego czynność trwa, i nie reaguje
na drugie naciśnięcie. Gdy coś się nie uda, Posato mówi, co poszło nie tak i
co zrobić dalej. **Synchronizuj teraz** podaje, kiedy synchronizacja się
skończyła albo dlaczego się nie udała, a **Usuń przestrzeń** potwierdza, że
przestrzeń zniknęła. Jeśli pojawi się **Synchronizacja wymaga uwagi**,
poradnik [Synchronizacja wymaga uwagi](guide:sync-needs-attention) podpowie,
co zrobić.

![Synchronizuj teraz na Macu w trakcie działania, ze wskaźnikiem postępu](screen:mac/sync-running)
