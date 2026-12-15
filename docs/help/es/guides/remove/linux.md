1. Si sincronizas y quieres borrar también tus datos sincronizados, elimina
   antes el espacio de trabajo, como explica [Eliminar un espacio de
   trabajo](guide:remove-workspace).
2. En un terminal, ejecuta `sudo apt remove posato` y escribe tu
   contraseña. Así se elimina el servicio de pausa, se restauran
   `/etc/hosts` y tu resolución de nombres, se quita una pausa en curso y
   se elimina la entrada **Abrir Posato al iniciar sesión**.
3. Para borrar también tus datos, borra la carpeta `Posato` de
   `~/.local/share`.
