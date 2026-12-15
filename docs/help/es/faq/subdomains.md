---
question: ¿Un sitio web en pausa cubre sus subdominios?
---

Sí. Al añadir example.com también se pausan www.example.com y cualquier
otro subdominio, como news.example.com. Un subdominio que añadas por
separado no pausa el sitio web del que forma parte.

> [!only linux]
> Un navegador con su propio DNS sobre HTTPS puede seguir abriendo un
> subdominio, y si este ordenador no resuelve los nombres con
> systemd-resolved, solo se pausan el sitio web y su nombre con www.

> [!only windows]
> Un navegador con su propio DNS sobre HTTPS puede seguir abriendo un
> subdominio.
