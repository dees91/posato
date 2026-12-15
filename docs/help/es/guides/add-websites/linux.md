1. Abre **Conjuntos** y el conjunto.
2. En **Añadir sitios web**, escribe un dominio como example.com y haz clic en
   **Añadir** {1}. Para añadir varios sitios web, pégalos todos y haz clic en
   **Añadir** una sola vez. Posato te dice entonces cuántos ha añadido y
   cuántos ya estaban en la lista.

   ![El conjunto Work con el campo Añadir sitios web y dos sitios web](screen:websites)

3. Cada sitio web tiene su propia fila. Debajo, Posato muestra "También
   pausa www.example.com", y la fila cubre además todos los subdominios
   del sitio web.
4. Para cambiar un sitio web, haz clic en su fila, edita el dominio y haz clic en
   **Guardar cambios**.
5. Para eliminar un sitio web, haz clic en el botón de menú al final de su fila y elige **Eliminar** {2}.

   ![Las acciones de example.com](screen:row-actions)

> [!only linux]
> Un navegador con su propio DNS sobre HTTPS todavía puede abrir un
> subdominio, pero no el sitio web ni su nombre con www. Si este ordenador
> no resuelve los nombres a través de systemd-resolved, o usa DNS sobre
> TLS, DNSSEC estricto o una VPN que gestiona todos los nombres, Posato
> pausa solo el sitio web y su nombre con www.
