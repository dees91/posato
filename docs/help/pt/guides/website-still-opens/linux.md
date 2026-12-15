1. Abra **Sessão** e verifique se há uma pausa em andamento neste computador.
   Se você a iniciou em outro dispositivo e ela não está aqui, veja
   [Uma pausa não chegou a outro dispositivo](guide:pause-not-reached).
2. Abra **Conjuntos** e o conjunto que a pausa usa, e verifique se o site
   está nele. Um site que você adiciona durante uma pausa é pausado na
   hora, a menos que este dispositivo já pause o máximo que consegue. Nesse
   caso, ele continua abrindo até haver espaço.
3. Verifique se o site não tem regra para abrir por pouco tempo nem
   janela do limite diário aberta em **Sessão**.
4. Desative o DNS seguro, ou DNS sobre HTTPS, no navegador. Com ele ativado,
   o navegador ainda consegue chegar aos subdomínios do site.
5. Feche o navegador e abra o site de novo.

> [!only linux]
> O Posato bloqueia o site, o nome `www` dele e os subdomínios. Se o
> computador não consulta nomes pelo `systemd-resolved`, ou usa DNS por
> TLS, DNSSEC estrito, uma VPN que trata todos os nomes ou um servidor DNS
> definido só para alguns domínios, o Posato bloqueia apenas o site e o
> nome `www` dele. Um acesso pelo endereço do site ou por outro nome dele
> não é bloqueado, e não há página de pausa.
