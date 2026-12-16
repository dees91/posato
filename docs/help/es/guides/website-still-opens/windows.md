1. Abre **Sesión** y comprueba que hay una pausa en curso en este ordenador.
   Si la has empezado en otro dispositivo y aquí no está, consulta
   [Una pausa no ha llegado a otro dispositivo](guide:pause-not-reached).
2. Abre **Conjuntos** y el conjunto que usa la pausa, y comprueba que el
   sitio web está en él. Un sitio web que añades durante una pausa queda en
   pausa al momento, salvo que este dispositivo ya pause todos los que
   puede. En ese caso se sigue abriendo hasta que haya sitio.
3. Comprueba que el sitio web no tiene ninguna regla para abrirse un rato
   ni una ventana de límite diario abierta en **Sesión**.
4. Desactiva cualquier VPN o proxy, porque en Windows los dos se saltan
   Posato.
5. Cierra el navegador y vuelve a abrir el sitio web. Una conexión que ya
   estaba abierta cuando empezó la pausa sigue abierta.

> [!only windows]
> Posato pausa sitios web solo para la cuenta de Windows que lo instaló. Un
> navegador con su propio DNS sobre HTTPS todavía puede llegar a un
> subdominio, y si el propio Windows usa DNS sobre HTTPS, Posato solo
> bloquea las direcciones que conoce. Un sitio que cambia a direcciones
> nuevas puede abrirse durante hasta un minuto, más o menos. No hay página
> de pausa.
