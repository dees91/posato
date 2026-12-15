1. Abre Posato. En el paso de acceso de la primera configuración, haz clic
   en **Permitir pausas en este ordenador**.
2. Escribe tu contraseña en el cuadro de diálogo que muestra el escritorio.
   Posato muestra "Instalando el servicio de pausa…" y después "Servicio
   de pausa instalado".
3. Continúa con la primera configuración.

Si has cerrado el cuadro de la contraseña, Posato indica "No se ha instalado
el servicio de pausa". Vuelve a hacer clic en **Permitir pausas en este
ordenador**. Si te has saltado el paso, Posato te pide la contraseña cuando
inicias tu primera pausa.

Para comprobar que el servicio está en marcha, ejecuta
`systemctl is-active posato-helper` en un terminal. Debe mostrar `active`.

No se puede pausar una app cuya entrada en el menú de aplicaciones inicia
un script, un intérprete o Flatpak.
