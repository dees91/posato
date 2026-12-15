1. Abra **Sessão** e verifique se há uma pausa em andamento neste computador.
   Se você a iniciou em outro dispositivo e ela não está aqui, veja
   [Uma pausa não chegou a outro dispositivo](guide:pause-not-reached).
2. Abra **Conjuntos** e o conjunto que a pausa usa, e verifique se o site
   está nele. Um site que você adiciona durante uma pausa é pausado na
   hora, a menos que este dispositivo já pause o máximo que consegue. Nesse
   caso, ele continua abrindo até haver espaço.
3. Verifique se o site não tem regra para abrir por pouco tempo nem
   janela do limite diário aberta em **Sessão**.
4. Desligue a VPN ou o proxy, porque os dois passam por fora do Posato no
   Windows.
5. Feche o navegador e abra o site de novo. Uma conexão que já estava
   aberta quando a pausa começou continua aberta.

> [!only windows]
> O Posato pausa sites só na conta do Windows que o instalou. Um navegador
> com seu próprio DNS sobre HTTPS ainda consegue chegar a um subdomínio, e
> se o próprio Windows usar DNS sobre HTTPS, o Posato bloqueia só os
> endereços que conhece. Um site que muda para endereços novos pode abrir
> por até cerca de um minuto. Não há página de pausa.
