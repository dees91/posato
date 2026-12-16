1. Ouvrez **Ensembles** et l’ensemble.
2. Dans **Ajouter des sites**, saisissez un domaine comme example.com, puis
   cliquez sur **Ajouter** {1}. Pour ajouter plusieurs sites, collez-les tous et
   cliquez sur **Ajouter** une seule fois. Posato indique alors combien il en a
   ajouté et combien figuraient déjà dans la liste.

   ![L’ensemble Work avec le champ Ajouter des sites et deux sites](screen:websites)

3. Chaque site a sa propre ligne. En dessous, Posato affiche « Met aussi en
   pause www.example.com », et la ligne couvre aussi tous les sous-domaines
   du site.
4. Pour modifier un site, cliquez sur sa ligne, modifiez le domaine, puis cliquez sur
   **Enregistrer**.
5. Pour supprimer un site, cliquez sur le bouton de menu au bout de sa ligne et
   choisissez **Supprimer** {2}.

   ![Les actions d’example.com](screen:row-actions)

> [!only linux]
> Un navigateur qui utilise son propre DNS over HTTPS peut encore ouvrir un
> sous-domaine, mais pas le site ni sa variante www. Si cet ordinateur ne
> résout pas les noms par systemd-resolved, ou s’il utilise DNS over TLS,
> un DNSSEC strict ou un VPN qui traite tous les noms, Posato ne met en
> pause que le site et sa variante www.
