---
title: "Posato 1.8: sincronización en segundos, incluso con un historial largo"
description: Los cambios llegan a tus otros dispositivos en pocos segundos, un historial largo ya no ralentiza la sincronización y cada botón muestra que está trabajando.
version: "1.8"
date: 2026-12-09
---

Posato 1.8 trata de la sincronización. Un espacio de trabajo que llevas
meses usando se sincroniza ahora tan rápido como uno nuevo, y los cambios
llegan a tus otros dispositivos en segundos en lugar de minutos.

![Sesión en un Mac después de Sincronizar ahora, con el aviso de que este dispositivo acaba de terminar de sincronizarse](screen:mac/sync-finished)

## Los cambios llegan en pocos segundos

Un dispositivo con Posato abierto busca cambios cada 10 segundos más o
menos. Lo mismo hace un ordenador en el que Posato sigue funcionando con la
ventana cerrada, como un Mac con Posato en la barra de menús. Un cambio por
iCloud suele llegar en pocos segundos. Un cambio por una carpeta de
sincronización suele llegar pocos segundos después de que el servicio de la
carpeta lo entregue. Antes de la 1.8, un Mac con la ventana cerrada podía
esperar hasta 30 minutos, y un iPhone con Posato abierto no veía un cambio
hasta que volvías a abrir Posato.

La sincronización sigue sin estar garantizada: una app cerrada o un
dispositivo en reposo se pone al día más tarde. Los
[límites](/es/limits/) indican cuándo llega un cambio a cada sistema.

## Un historial largo ya no ralentiza la sincronización

Guardar un cambio y recibirlo ya no tarda más a medida que crece el
historial, y cada dispositivo guarda un resumen compacto de los cambios
antiguos en lugar de todos ellos. Un dispositivo nuevo también se une mucho
más rápido a un espacio de trabajo de iCloud con un historial largo. En una
prueba con un iPhone, unirse a un espacio de trabajo con unos 2.000 cambios
llevó menos de 30 segundos, cuando antes llevaba más de 30 minutos.

Con un historial largo, **Sincronizar con iCloud** vincula ahora un Mac o un
iPhone con una sola pulsación, y **Eliminar espacio de trabajo** termina en
un iPhone con una sola pulsación. Si la vinculación se detiene a medias,
Posato te pide que vuelvas a elegir **Sincronizar con iCloud**. Las guías
sobre cómo [sincronizar un iPhone y un Mac](guide:sync-iphone-and-mac) y
cómo [eliminar un espacio de trabajo](guide:remove-workspace) explican
ambos pasos.

![La fila de iCloud en Sesión en un iPhone vinculado a un espacio de trabajo con un historial largo](screen:iphone/sync-linked)

## Cada botón muestra que está trabajando

En todos los sistemas, un botón indica mientras su acción está en marcha e
ignora una segunda pulsación. Cuando algo falla, Posato te dice qué ha
salido mal y qué hacer a continuación. **Sincronizar ahora** informa de
cuándo terminó la sincronización o por qué falló, y **Eliminar espacio de
trabajo** confirma que el espacio de trabajo ya no existe. Si ves **La
sincronización requiere atención**, la guía
[La sincronización requiere atención](guide:sync-needs-attention) te dice
qué hacer.

![Sincronizar ahora en un Mac mientras está en marcha, con un indicador de actividad](screen:mac/sync-running)
