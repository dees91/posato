---
screens:
  - id: updates
    # The Updates section shows only in a build with an update feed: stage the package with
    # `build -t desktop --update-feed` before `vm create`. That build asks about automatic checks once.
    setup:
      - update-consent --answer deny --timeout-seconds 20
    reach:
      - { action: tap, query: { id: about_title } }
      - { action: scrollTo, query: { id: update_check_now } }
      - { action: waitFor, state: exists, query: { id: update_check_now } }
    markers:
      - n: 1
        query: { id: update_check_now }
---

1. Open **About Posato** and click **Check for Updates…** {1} under
   **Updates**. The same command is in the Posato menu of the menu bar,
   below **About Posato**.

   ![About Posato with the Updates section](screen:updates)

2. When a newer version is found, click **Install Update**.
3. When the download has finished, click **Install and Relaunch**. Posato
   opens again on the new version and keeps your websites and workspace.
   If the new version needs the one-time setup again, Posato asks for it.
4. If Posato says "The update can’t be installed now", do what it names:
   end the current pause, a scheduled one included, or quit another copy of
   Posato, then check for updates again.

> [!only mac]
> The first time setup finishes, Posato asks "Check for updates
> automatically?". **Check Automatically** lets it ask GitHub once a day;
> **Don't Check** leaves it to you. You can change this later with **Check
> for updates automatically** under **Updates** in About Posato. Posato 1.0
> cannot update itself: download the new DMG, quit Posato, replace it in
> Applications, and open it again.
