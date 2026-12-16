---
question: Czy wstrzymana strona obejmuje swoje subdomeny?
---

Tak: dodanie example.com wstrzymuje też www.example.com i każdą inną
subdomenę, na przykład news.example.com. Subdomena dodana osobno nie
wstrzymuje strony nad nią.

> [!only linux]
> Przeglądarka z własnym DNS over HTTPS może nadal otworzyć subdomenę. Jeśli
> ten komputer nie rozwiązuje nazw przez systemd-resolved, wstrzymana jest
> tylko sama strona i jej nazwa z www.

> [!only windows]
> Przeglądarka z własnym DNS over HTTPS może nadal otworzyć subdomenę.
