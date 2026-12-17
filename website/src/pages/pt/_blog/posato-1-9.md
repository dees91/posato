---
title: "Posato 1.9: um limite diário para sites"
description: Dê a um site alguns minutos por dia durante uma pausa, bloqueie os subdomínios dele em todos os sistemas e saiba no iPhone quando uma pausa começa no seu Mac.
version: "1.9"
date: 2026-12-17
---

O Posato 1.9 deixa um site abrir por alguns minutos durante uma pausa, até
um limite que você define para o dia. Um site pausado agora cobre os
subdomínios dele em todos os sistemas, e o iPhone fica sabendo de uma
pausa iniciada em outro dispositivo Apple mesmo com o Posato fechado.

![A Sessão em um Mac durante uma pausa, com example.com em Limite diário e a opção de 5, 10 ou 15 minutos](screen:mac/session-daily-limit)

Atualize o Posato em todos os seus dispositivos. Um dispositivo que ainda
esteja no Posato 1.8 para de sincronizar assim que outro dispositivo define
um limite diário ou abre uma janela, mostra **A sincronização precisa de
atenção** e mantém o site pausado. Um dispositivo na 1.7 ou anterior pode
deixar de receber alterações depois que um dispositivo na 1.9 sincroniza.

## Um limite diário para um site

Em um conjunto de pausa, dê a um site um limite diário de 15, 30 ou 45
minutos, 1 hora ou 2 horas. Durante uma pausa, a Sessão mostra o site em
**Limite diário**, e você o abre por 5, 10 ou 15 minutos de cada vez. A
janela inteira conta assim que abre, mesmo que você feche o site antes, e o
total se renova à meia-noite.

![O menu de example.com em um conjunto de pausa no Mac, com Limite diário abaixo de Abrir por pouco tempo](screen:mac/row-menu)

![As opções de limite diário para example.com no iPhone, de 15 minutos a 2 horas](screen:iphone/limit-dialog)

Seus dispositivos compartilham um único total. Uma janela aberta no
celular abre o site também nos seus outros dispositivos assim que eles
sincronizam, e os minutos são descontados em todos. Um site tem um limite
diário ou uma regra de **Abrir por pouco tempo**, nunca os dois. No Mac,
**Fechar agora** encerra uma janela antes da hora, e a página de pausa no
navegador mostra os minutos que restam hoje.

O guia [Dar a um site um limite diário](guide:daily-limit) mostra cada
passo no seu sistema, e os [limites](/pt/limits/) explicam com que rapidez
um site volta a fechar quando uma janela termina.

## Os subdomínios também são pausados

Um site pausado agora cobre o nome `www` e todos os subdomínios dele no
Mac, no Android, no Linux e no Windows, como já acontecia no iPhone. Pausar
`example.com` também pausa `news.example.com`. Um subdomínio que você
adiciona nunca cobre o domínio principal, e um nome que só termina do mesmo
jeito, como `notexample.com`, não entra na pausa. No Windows, um site que
compartilha um endereço com um site pausado ainda pode ser bloqueado junto
com ele.

![Um navegador no Android mostra que news.example.com está pausado, embora o conjunto tenha só example.com](screen:android/subdomain-paused)

No Linux e no Windows, o serviço do Posato agora responde às consultas de
nomes do computador durante uma pausa. Um site pausado recebe um endereço
que não leva a lugar nenhum, e todos os outros nomes seguem para os
servidores DNS que o computador já usa. O serviço só compara cada nome com
a pausa e não guarda nenhum registro dos nomes. Se o serviço parar, os
nomes continuam sendo resolvidos, então um serviço parado nunca deixa você
sem conexão. Os [limites](/pt/limits/) listam as configurações em que os
subdomínios não são bloqueados.

## Um aviso no iPhone quando uma pausa começa em outro dispositivo

Quando você inicia uma pausa no Mac ou em outro dispositivo Apple, ou a
encerra antes da hora, o iPhone pode mostrar um aviso em cerca de um
minuto, mesmo com o Posato em segundo plano ou fechado. Isso funciona para
dispositivos que sincronizam pelo iCloud, com **Notificações de pausa**
ativadas, e pausas programadas não enviam aviso. O aviso é genérico e não
cita nenhum conjunto de pausa, site ou dispositivo, e abrir o Posato aplica
a alteração.

![O aviso no iPhone de que uma pausa começou em outro dispositivo](screen:iphone/pause-notice)

## Pausas mais estáveis no Mac

Quando você muda os sites de uma pausa em andamento no Mac, o Posato agora
troca a lista no lugar. Antes, ele a esvaziava primeiro, e por uma fração
de segundo um site pausado podia carregar.

## Ajuda no posato.app

Esta versão também traz [ajuda](help:) ao posato.app: guias com os passos
em cada sistema e respostas para perguntas frequentes.
