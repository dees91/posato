1. Ouvrez Posato. À l’étape d’accès du premier lancement, cliquez sur
   **Autoriser les pauses sur cet ordinateur**.
2. Saisissez votre mot de passe dans la fenêtre que le bureau affiche.
   Posato affiche « Installation du service de mise en pause… », puis
   « Service de pause installé ».
3. Poursuivez le premier lancement.

Si vous avez fermé la fenêtre du mot de passe, Posato indique « Le service
de pause n’a pas été installé. » Cliquez de nouveau sur **Autoriser les
pauses sur cet ordinateur**. Si vous avez passé l’étape, Posato demande le
mot de passe quand vous lancez votre première pause.

Pour vérifier que le service tourne, lancez `systemctl is-active posato-helper`
dans un terminal. Il affiche `active`.

Une app dont l’entrée dans le menu des applications lance un script, un
interpréteur ou Flatpak ne peut pas être mise en pause.
