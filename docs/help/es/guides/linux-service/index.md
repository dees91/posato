---
title: El servicio del sistema de Posato
summary: Qué hace el servicio de pausa de Posato en Linux, cómo se instala y cómo se elimina.
---

En Linux, las pausas las aplica un pequeño servicio del sistema llamado
`posato-helper`. Posato lo instala una sola vez, con tu contraseña, durante
la primera configuración. Solo tu cuenta de usuario y el sistema pueden
enviarle peticiones.

Mientras dura una pausa, el servicio añade los sitios web en pausa a
`/etc/hosts`, responde a las búsquedas de nombres de esos sitios y de sus
subdominios con una dirección que no lleva a ninguna parte y cierra las
apps en pausa que hayas elegido, así que guarda antes tu trabajo en ellas.
Lo deshace todo cuando termina la pausa, aunque Posato ya esté cerrado, y
mantiene la pausa si reinicias el ordenador.

Nada de lo que gestiona el servicio sale de tu ordenador. Al eliminar el
paquete de Posato se elimina el servicio y se restauran `/etc/hosts` y tus
búsquedas de nombres.
