1. Abra **Sessão** e verifique se há uma pausa em andamento neste celular.
   Se você a iniciou em outro dispositivo e ela não está aqui, veja
   [Uma pausa não chegou a outro dispositivo](guide:pause-not-reached).
2. Abra **Conjuntos** e o conjunto que a pausa usa, e verifique se o site
   está nele. Um site que você adiciona durante uma pausa é pausado na
   hora, a menos que este dispositivo já pause o máximo que consegue. Nesse
   caso, ele continua abrindo até haver espaço.
3. Verifique se o site não tem regra para abrir por pouco tempo nem
   janela do limite diário aberta em **Sessão**.
4. Desligue qualquer outra VPN. O Posato bloqueia sites por uma VPN local,
   e o Android executa só uma VPN por vez.
5. Nas configurações do Android, deixe o DNS privado desativado ou
   automático, e desative o DNS seguro no navegador, se ele tiver essa
   opção. Um servidor de DNS privado no modo estrito ou o DNS sobre HTTPS
   do próprio navegador passam por fora do Posato.
6. Feche a aba e abra o site de novo.

> [!only android]
> O Posato precisa de todas as permissões descritas em
> [Permitir a VPN, as notificações, o acesso ao uso, a sobreposição a outros apps e os alarmes exatos](guide:android-permissions).
> Não há página de pausa: um site pausado simplesmente não carrega.
