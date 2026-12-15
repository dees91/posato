---
title: "Um site ainda abre durante uma pausa"
summary: "Descubra por que um site abre durante uma pausa e o que você pode mudar."
---

O Posato pausa um site só no dispositivo em que há uma pausa em andamento,
e só se o site estiver no conjunto de pausa que essa pausa usa. Um site
com regra para abrir por pouco tempo, ou com uma janela do limite diário
que você abriu, abre durante a pausa de propósito até o tempo acabar.

Cada sistema bloqueia sites do seu jeito, e cada jeito tem brechas que o
Posato não consegue fechar. No Mac, o Posato bloqueia o Safari e o Google
Chrome; outros navegadores, um acesso pelo endereço IP e a Retransmissão
Privada do iCloud passam por fora, e a pausa não começa a bloquear
enquanto uma VPN ou um proxy manual estiver ligado. No Android, uma VPN
local responde às consultas de nome do site, e outra VPN, o DNS privado
no modo estrito ou um navegador com seu próprio DNS sobre HTTPS passam por
fora. No Linux e no Windows, o Posato não entrega um endereço utilizável
para o site, o nome `www` dele e os subdomínios; um navegador com seu
próprio DNS sobre HTTPS ainda consegue chegar a um subdomínio, e um acesso
pelo endereço IP no Linux, ou uma VPN ou um proxy no Windows, passam por
fora. Uma página que já estava aberta ou guardada pelo navegador pode
continuar na tela.

O Posato cria um obstáculo, não uma tranca: você sempre pode encerrar a
pausa antes ou remover o Posato. As etapas do seu sistema mostram o que
verificar.
