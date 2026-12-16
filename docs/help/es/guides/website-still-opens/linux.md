1. Abre **Sesión** y comprueba que hay una pausa en curso en este ordenador.
   Si la has empezado en otro dispositivo y aquí no está, consulta
   [Una pausa no ha llegado a otro dispositivo](guide:pause-not-reached).
2. Abre **Conjuntos** y el conjunto que usa la pausa, y comprueba que el
   sitio web está en él. Un sitio web que añades durante una pausa queda en
   pausa al momento, salvo que este dispositivo ya pause todos los que
   puede. En ese caso se sigue abriendo hasta que haya sitio.
3. Comprueba que el sitio web no tiene ninguna regla para abrirse un rato
   ni una ventana de límite diario abierta en **Sesión**.
4. Desactiva el DNS seguro, o DNS sobre HTTPS, en tu navegador. Si está
   activado, el navegador todavía puede llegar a los subdominios del sitio
   web.
5. Cierra el navegador y vuelve a abrir el sitio web.

> [!only linux]
> Posato bloquea el sitio web, su nombre `www` y sus subdominios. Si el
> ordenador no resuelve los nombres a través de `systemd-resolved`, o usa
> DNS sobre TLS, DNSSEC estricto, una VPN que gestiona todos los nombres o
> un servidor DNS configurado solo para algunos dominios, Posato bloquea
> solo el sitio web y su nombre `www`. Una visita por la dirección del
> sitio o por otro de sus nombres no se bloquea, y no hay página de pausa.
