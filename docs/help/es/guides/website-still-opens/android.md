1. Abre **Sesión** y comprueba que hay una pausa en curso en este teléfono.
   Si la has empezado en otro dispositivo y aquí no está, consulta
   [Una pausa no ha llegado a otro dispositivo](guide:pause-not-reached).
2. Abre **Conjuntos** y el conjunto que usa la pausa, y comprueba que el
   sitio web está en él. Un sitio web que añades durante una pausa queda en
   pausa al momento, salvo que este dispositivo ya pause todos los que
   puede. En ese caso se sigue abriendo hasta que haya sitio.
3. Comprueba que el sitio web no tiene ninguna regla para abrirse un rato
   ni una ventana de límite diario abierta en **Sesión**.
4. Desactiva cualquier otra VPN. Posato bloquea los sitios web mediante una
   VPN local, y Android solo ejecuta una VPN a la vez.
5. En los ajustes de Android, pon el DNS privado en desactivado o
   automático, y desactiva el DNS seguro de tu navegador si lo tiene. Un
   servidor de DNS privado en modo estricto o el DNS sobre HTTPS propio de
   un navegador se saltan Posato.
6. Cierra la pestaña y vuelve a abrir el sitio web.

> [!only android]
> Posato necesita todos los permisos que se describen en
> [Permitir la VPN, las notificaciones, el acceso a datos de uso, mostrar sobre otras aplicaciones y las alarmas exactas](guide:android-permissions).
> No hay página de pausa: un sitio web en pausa no carga.
