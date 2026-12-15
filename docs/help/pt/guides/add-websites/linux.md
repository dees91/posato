1. Abra **Conjuntos** e o conjunto.
2. Em **Adicionar sites**, digite um domínio como example.com e clique em
   **Adicionar** {1}. Para adicionar vários sites, cole todos e clique em
   **Adicionar** uma vez só. O Posato informa quantos adicionou e quantos já
   estavam na lista.

   ![O conjunto Work com o campo Adicionar sites e dois sites](screen:websites)

3. Cada site ganha uma linha própria. Embaixo dela, o Posato mostra "Também
   pausa www.example.com", e a linha vale também para todos os subdomínios
   do site.
4. Para alterar um site, clique na linha, edite o domínio e clique em
   **Salvar alterações**.
5. Para remover um site, clique no botão de menu no fim da linha e escolha
   **Remover** {2}.

   ![As ações de example.com](screen:row-actions)

> [!only linux]
> Um navegador com DNS sobre HTTPS próprio ainda pode abrir um subdomínio, mas não
> o site nem o endereço com www. Se este computador não resolve nomes pelo
> systemd-resolved, ou usa DNS over TLS, DNSSEC estrito ou uma VPN que cuida
> de todos os nomes, o Posato pausa só o site e o endereço com www.
