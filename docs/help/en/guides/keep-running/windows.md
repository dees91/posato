---
screens:
  - id: about-background
    reach:
      - { action: tap, query: { id: about_title } }
      - { action: waitFor, state: exists, query: { id: residence_quit } }
    markers:
      - n: 1
        query: { id: residence_quit }
---

1. Close Posato's window. Posato keeps running with its icon in the
   notification area. The first time you close it, Posato says that your
   pause and schedules keep working; click **OK**.
2. Click the Posato icon for **Start a session…**, **End session early…**,
   or **Open Posato**, which shows the window again. You can also open
   Posato from the Start menu.
3. To have Posato start when you log in, click **About Posato** in the
   sidebar and, under **In the background**, turn on **Open Posato at
   login**. It starts with its window closed.

   ![About Posato, with Open Posato at login and Quit Posato](screen:about-background)

4. To quit, click **Quit Posato** {1} there, or choose it in the icon's
   menu. While a schedule is on, Posato asks **Quit Posato?** first: click
   **Quit** to quit anyway, or **Keep Posato open**.
