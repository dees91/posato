---
screens:
  - id: this-mac
    reach:
      - { action: tap, query: { id: session_title } }
      - { action: scrollTo, query: { id: mac_setup_row } }
      - { action: tap, query: { id: mac_setup_row } }
      - { action: scrollTo, query: { id: mac_standing_grant } }
      - { action: waitFor, state: exists, query: { id: mac_standing_grant } }
    gap: Both ids exist, but in a Mac guest the Start sessions without the password switch sits below the window edge, and `scrollTo` cannot move the Session page there, since its wheel events leave the page where it is (`QUALITY-030`, ELEMENT_NOT_FOUND). Only the host's `vm scroll` moves it, and a guide's setup runs inside the guest.
---

1. End a pause that is running. The switch can change only between
   pauses.
2. In **Session**, click the **This Mac** row to show its options.
3. Turn on **Start sessions without the password**. macOS asks once for an
   administrator's name and password.

   ![The This Mac options in Session, with Start sessions without the password](screen:this-mac)

4. To go back to a password prompt for each pause, turn the switch off.

Turning the switch off also stops schedules from starting on their own on
this Mac.
