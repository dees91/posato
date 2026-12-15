---
question: Um site pausado também pausa os subdomínios dele?
---

Sim: adicionar example.com também pausa www.example.com e todos os outros
subdomínios, como news.example.com. Um subdomínio que você adiciona
sozinho não pausa o site acima dele.

> [!only linux]
> Um navegador com DNS sobre HTTPS próprio ainda pode abrir um subdomínio,
> e se este computador não resolve nomes pelo systemd-resolved, só o site
> e o nome dele com www ficam pausados.

> [!only windows]
> Um navegador com DNS sobre HTTPS próprio ainda pode abrir um subdomínio.
