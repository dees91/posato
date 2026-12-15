---
screens:
  - id: about-background
    reach:
      - { action: tap, query: { id: about_title } }
      - { action: scrollTo, query: { id: residence_quit } }
      - { action: waitFor, state: exists, query: { id: residence_quit } }
    markers:
      - n: 1
        query: { id: residence_quit }
---

1. Close Posato's window. The first time, Posato tells you it is still
   running and where to open it again.
2. To open the window again, click Posato's icon in the status area and
   choose **Open Posato**. With no icon, open Posato from the applications
   menu.
3. To end a pause from the icon, choose **End session early…**.
4. To stop Posato, open **About Posato** and click **Quit Posato** {1}. If
   a schedule is on, confirm with **Quit**.

   ![About Posato, with Open Posato at login and Quit Posato](screen:about-background)

> [!only linux]
> Quitting Posato stops new scheduled pauses from starting; a running pause
> still ends on time. Turn on **Open Posato at login** in About Posato to
> have it start in the background when you log in.
