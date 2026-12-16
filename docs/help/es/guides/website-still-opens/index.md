---
title: Un sitio web se sigue abriendo durante una pausa
summary: Averigua por qué se abre un sitio web durante una pausa y qué puedes cambiar.
---

Posato pausa un sitio web solo en un dispositivo donde hay una pausa en
curso, y solo si el sitio web está en el conjunto de pausa que usa esa
pausa. Un sitio web con una regla para abrirse un rato, o con una ventana
de límite diario que has abierto, se abre a propósito durante una pausa
hasta que se acaba su tiempo.

Cada sistema bloquea los sitios web a su manera, y cada manera tiene
huecos que Posato no puede cerrar. En un Mac, Posato bloquea Safari y
Google Chrome; otros navegadores, una visita por dirección IP y el Relay
privado de iCloud se lo saltan, y una pausa no empieza a bloquear mientras
haya una VPN o un proxy manual activados. En Android, una VPN local
responde a las consultas del nombre del sitio web, y otra VPN, el DNS
privado en modo estricto o un navegador con su propio DNS sobre HTTPS se
lo saltan. En Linux y Windows, Posato no da al sitio web, a su nombre
`www` ni a sus subdominios ninguna dirección utilizable; un navegador con
su propio DNS sobre HTTPS todavía puede llegar a un subdominio, y una
visita por dirección IP en Linux, o una VPN o un proxy en Windows, se lo
saltan. Una página que ya estaba abierta o que el navegador tenía guardada
puede seguir en pantalla.

Posato añade fricción, no un candado: siempre puedes terminar una pausa
antes o eliminar Posato. Los pasos para tu sistema indican qué comprobar.
