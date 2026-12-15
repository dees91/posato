---
title: "Posato 1.8: sincronização em segundos, mesmo com um histórico longo"
description: As alterações chegam aos seus outros dispositivos em poucos segundos, um histórico longo não deixa mais a sincronização lenta e cada botão mostra que está trabalhando.
version: "1.8"
date: 2026-12-09
---

O Posato 1.8 é sobre sincronização. Um espaço de trabalho usado há meses
agora sincroniza tão rápido quanto um novo, e as alterações chegam aos seus
outros dispositivos em segundos, e não em minutos.

![A Sessão em um Mac depois de Sincronizar agora, avisando que este dispositivo acabou de sincronizar](screen:mac/sync-finished)

## As alterações chegam em poucos segundos

Um dispositivo com o Posato aberto procura alterações a cada 10 segundos,
mais ou menos. O mesmo vale para um computador em que o Posato continua
rodando com a janela fechada, como um Mac com o Posato na barra de menus.
Uma alteração pelo iCloud costuma chegar em poucos segundos. Uma alteração
por uma pasta de sincronização costuma chegar poucos segundos depois que o
serviço da pasta a entrega. Antes da 1.8, um Mac com a janela fechada podia
esperar até 30 minutos, e um iPhone com o Posato aberto só via uma
alteração quando você abria o Posato de novo.

A sincronização continua sem garantia: um app fechado ou um dispositivo em
repouso se atualiza depois. Os [limites](/pt/limits/) dizem quando uma
alteração chega a cada sistema.

## Um histórico longo não deixa mais a sincronização lenta

Salvar e receber uma alteração não demora mais à medida que o histórico
cresce, e cada dispositivo guarda um resumo compacto das alterações antigas
em vez de todas elas. Um novo dispositivo também entra muito mais rápido em
um espaço de trabalho do iCloud com um histórico longo. Num teste com um
iPhone, entrar em um espaço de trabalho com cerca de 2.000 alterações levou
menos de 30 segundos, onde antes levava mais de 30 minutos.

Com um histórico longo, **Sincronizar com o iCloud** agora vincula um Mac
ou um iPhone com um só toque, e **Remover espaço de trabalho** termina no
iPhone com um só toque. Se a vinculação parar no meio, o Posato pede que
você escolha **Sincronizar com o iCloud** de novo. Os guias sobre como
[sincronizar um iPhone e um Mac](guide:sync-iphone-and-mac) e como
[remover um espaço de trabalho](guide:remove-workspace) mostram os dois
passos.

![A linha do iCloud na Sessão de um iPhone vinculado a um espaço de trabalho com um histórico longo](screen:iphone/sync-linked)

## Cada botão mostra que está trabalhando

Em todos os sistemas, um botão mostra quando sua ação está em andamento e
ignora um segundo toque. Quando algo falha, o Posato diz o que deu errado e
o que fazer em seguida. **Sincronizar agora** informa quando a
sincronização terminou ou por que falhou, e **Remover espaço de trabalho**
confirma que o espaço de trabalho foi removido. Se aparecer **A
sincronização precisa de atenção**, o guia
[A sincronização precisa de atenção](guide:sync-needs-attention) diz o que
fazer.

![Sincronizar agora em um Mac enquanto roda, com um indicador de atividade](screen:mac/sync-running)
