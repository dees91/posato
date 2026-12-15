---
screens:
  - id: this-mac
    reach:
      - { action: tap, query: { id: session_title } }
    gap: The This Mac row in Session has no id, and its label "This Mac" is translated, so no step expands it in every language; the Start sessions without the password switch has no id either, so no marker can point at it. `QUALITY-029` gives both an id; the reach then taps the row, scrolls to the switch, and waits for it.
---

1. End a pause that is running. The switch can change only between
   pauses.
2. In **Session**, click the **This Mac** row to show its options.
3. Turn on **Start sessions without the password**. macOS asks once for an
   administrator's name and password.

   ![The This Mac options in Session, with Start sessions without the password](screen:this-mac)

4. To go back to a password prompt for each pause, turn the switch off.

> [!only mac]
> Turning the switch off also stops schedules from starting on their own on
> this Mac.
