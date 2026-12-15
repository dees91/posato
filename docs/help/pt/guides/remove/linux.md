1. Se você sincroniza e quer excluir também os dados sincronizados,
   remova primeiro o espaço de trabalho, como descreve
   [Remover um espaço de trabalho](guide:remove-workspace).
2. Em um terminal, execute `sudo apt remove posato` e digite sua senha.
   Isso remove o serviço de pausa, restaura o `/etc/hosts` e a consulta
   de nomes, limpa uma pausa em andamento e remove a entrada
   **Abrir o Posato ao iniciar sessão**.
3. Para excluir também os seus dados, exclua a pasta `Posato` em
   `~/.local/share`.
