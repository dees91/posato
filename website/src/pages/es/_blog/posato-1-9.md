---
title: "Posato 1.9: un límite diario para sitios web"
description: Dale a un sitio web unos minutos al día durante una pausa, bloquea sus subdominios en todos los sistemas y entérate en tu iPhone cuando empieza una pausa en tu Mac.
version: "1.9"
date: 2026-12-17
---

Posato 1.9 deja que un sitio web se abra unos minutos durante una pausa,
hasta un límite que tú fijas para el día. Un sitio web en pausa cubre ahora
sus subdominios en todos los sistemas, y un iPhone se entera de una pausa
iniciada en otro dispositivo de Apple aunque Posato esté cerrado.

![Sesión en un Mac durante una pausa, con example.com bajo Límite diario y la opción de 5, 10 o 15 minutos](screen:mac/session-daily-limit)

Actualiza Posato en todos tus dispositivos. Un dispositivo que siga con
Posato 1.8 deja de sincronizarse en cuanto otro dispositivo fija un límite
diario o abre una ventana, muestra **La sincronización requiere atención**
y mantiene el sitio web en pausa. Un dispositivo con la 1.7 o anterior
puede dejar de recibir cambios después de que se sincronice un dispositivo
con la 1.9.

## Un límite diario para un sitio web

En un conjunto de pausa, dale a un sitio web un límite diario de 15, 30 o
45 minutos, 1 hora o 2 horas. Durante una pausa, Sesión muestra el sitio
web bajo **Límite diario**, y lo abres 5, 10 o 15 minutos cada vez. La
ventana cuenta entera en cuanto se abre, aunque cierres el sitio antes, y
el total se renueva a medianoche.

![El menú de example.com en un conjunto de pausa en un Mac, con Límite diario debajo de Abrir un rato](screen:mac/row-menu)

![Las opciones de límite diario para example.com en un iPhone, de 15 minutos a 2 horas](screen:iphone/limit-dialog)

Tus dispositivos comparten un mismo total. Una ventana que abres en el
teléfono abre el sitio web también en tus otros dispositivos en cuanto se
sincronizan, y esos minutos se descuentan en todos. Un sitio web tiene un
límite diario o una regla de **Abrir un rato**, nunca las dos cosas. En un
Mac, **Cerrar ahora** termina una ventana antes de tiempo, y la página de
pausa del navegador muestra los minutos que quedan hoy.

La guía [Dar a un sitio web un límite diario](guide:daily-limit) muestra
cada paso en tu sistema, y los [límites](/es/limits/) explican con qué
rapidez se vuelve a cerrar un sitio web cuando termina una ventana.

## También se pausan los subdominios

Un sitio web en pausa cubre ahora su nombre `www` y todos sus subdominios
en Mac, Android, Linux y Windows, como ya hacía en el iPhone. Pausar
`example.com` también pausa `news.example.com`. Un subdominio que añades
nunca cubre su dominio principal, y un nombre que solo termina igual, como
`notexample.com`, no entra en la pausa. En Windows, un sitio web que comparte
una dirección con uno en pausa puede bloquearse igualmente junto con él.

![Un navegador en Android muestra que news.example.com está en pausa, aunque el conjunto solo incluye example.com](screen:android/subdomain-paused)

En Linux y Windows, el servicio de Posato responde ahora a las consultas de
nombres del ordenador durante una pausa. Un sitio web en pausa recibe una
dirección que no lleva a ninguna parte, y cualquier otro nombre sigue hacia
los servidores DNS que el ordenador ya usa. El servicio solo compara cada
nombre con la pausa y no guarda ningún registro de los nombres. Si el
servicio se detiene, los nombres se siguen resolviendo, así que un servicio
detenido nunca te deja sin conexión. Los [límites](/es/limits/) enumeran las
configuraciones en las que no se bloquean los subdominios.

## Un aviso en tu iPhone cuando una pausa empieza en otro dispositivo

Cuando inicias una pausa en tu Mac o en otro dispositivo de Apple, o la
terminas antes de tiempo, tu iPhone puede mostrar un aviso en un minuto más
o menos, aunque Posato esté en segundo plano o cerrado. Funciona con
dispositivos que se sincronizan por iCloud, cuando **Notificaciones de
pausa** está activado, y las pausas programadas no envían aviso. El aviso
es genérico y no nombra ningún conjunto de pausa, sitio web ni dispositivo,
y al abrir Posato se aplica el cambio.

![El aviso en un iPhone de que una pausa ha empezado en otro dispositivo](screen:iphone/pause-notice)

## Pausas más estables en el Mac

Cuando cambias los sitios web de una pausa en curso en el Mac, Posato
ahora sustituye la lista directamente. Antes la vaciaba primero, y durante
una fracción de segundo un sitio web en pausa podía cargarse.

## Ayuda en posato.app

Esta versión también trae [ayuda](help:) a posato.app: guías con los pasos
en cada sistema y respuestas a preguntas frecuentes.
