---
title: La advertencia del instalador y Control inteligente de aplicaciones
summary: Supera la advertencia de SmartScreen al instalar Posato en Windows y entiende por qué Control inteligente de aplicaciones lo bloquea.
---

El instalador de Posato para Windows todavía no está firmado. Por eso
Windows SmartScreen muestra una advertencia antes de ejecutarlo, y puedes
elegir ejecutarlo de todas formas. Con Control inteligente de aplicaciones
activado, Windows bloquea sin más los instaladores sin firmar, y Posato no
se puede instalar hasta que sus paquetes estén firmados.

El instalador necesita una vez la aprobación de un administrador, porque
también configura el servicio que pausa sitios web y apps. Ese servicio
funciona para la cuenta de Windows que instaló Posato, y solo se pausan
los sitios web y las apps de esa cuenta. Al desinstalar Posato, el
servicio se elimina.
