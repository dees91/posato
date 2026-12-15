---
screens: []
---

1. Open Posato. At the access step of the first run, click **Allow pausing
   on this computer**.
2. Enter your password in the dialog the desktop shows. Posato shows
   "Installing the pausing service…", then "Pausing service installed".
3. Continue the first run.

If you closed the password dialog, Posato says "The pausing service was
not installed." Click **Allow pausing on this computer** again. If you
skipped the step, Posato asks for the password when you start your first
pause.

To check that the service runs, run `systemctl is-active posato-helper` in
a terminal. It prints `active`.

> [!only linux]
> An app whose entry in the applications menu starts a script, an
> interpreter, or Flatpak cannot be paused.
