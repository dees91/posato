1. Si vous synchronisez et voulez aussi effacer vos données synchronisées,
   supprimez d’abord l’espace de travail, comme l’explique
   [Supprimer un espace de travail](guide:remove-workspace).
2. Dans un terminal, lancez `sudo apt remove posato` et saisissez votre mot
   de passe. Cela supprime le service de pause, rétablit `/etc/hosts` et
   votre résolution de noms, lève une pause en cours et supprime l’entrée
   **Ouvrir Posato à la connexion**.
3. Pour effacer aussi vos données, supprimez le dossier `Posato` dans
   `~/.local/share`.
