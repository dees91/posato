---
title: O serviço do sistema do Posato
summary: O que o serviço de pausa do Posato faz no Linux, como ele é instalado e como é removido.
---

No Linux, um pequeno serviço do sistema chamado `posato-helper` faz as
pausas. O Posato o instala uma única vez, com a sua senha, durante a
primeira configuração. Só a sua conta de usuário e o sistema podem enviar
pedidos a ele.

Enquanto uma pausa está em andamento, o serviço adiciona os sites pausados
ao `/etc/hosts`, responde às consultas de nome deles e dos subdomínios com
um endereço que não leva a lugar nenhum e encerra os apps pausados que
você escolheu, então salve antes o seu trabalho neles. Ele desfaz tudo
isso quando a pausa termina, mesmo que o Posato já esteja fechado, e
mantém a pausa depois de o computador reiniciar.

Nada do que o serviço processa sai do seu computador. Remover o pacote do
Posato remove o serviço e restaura o `/etc/hosts` e as suas consultas de
nome.
