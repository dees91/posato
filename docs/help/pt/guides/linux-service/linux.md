1. Abra o Posato. Na etapa de acesso da primeira configuração, clique em
   **Permitir pausas neste computador**.
2. Digite a sua senha na janela que o ambiente gráfico mostra. O Posato
   mostra "Instalando o serviço de pausa…" e depois "Serviço de pausa
   instalado".
3. Continue a primeira configuração.

Se você fechou a janela da senha, o Posato diz "O serviço de pausa não foi
instalado." Clique em **Permitir pausas neste computador** de novo. Se
você pulou a etapa, o Posato pede a senha quando você inicia a primeira
pausa.

Para conferir se o serviço está rodando, execute
`systemctl is-active posato-helper` em um terminal. Ele mostra `active`.

Um app cuja entrada no menu de aplicativos inicia um script, um
interpretador ou o Flatpak não pode ser pausado.
