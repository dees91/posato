---
screens:
  - id: about-notifications
    reach:
      - { action: tap, query: { id: about_title } }
    gap: The Pause notifications switch in About Posato has no id, so no step can wait for the screen and no marker can point at the switch in every language.
---

1. Click **About Posato** in the sidebar.
2. Under **Notifications**, turn on **Pause notifications**.

   ![About Posato, with the Pause notifications switch](screen:about-notifications)

3. If macOS asks whether Posato may send notifications, allow them.
4. If the switch cannot be turned on and says that notifications are
   turned off for Posato, click **Open System Settings** and turn on
   notifications for Posato there.

> [!only mac]
> When a pause from another device reaches this Mac but is not blocking
> yet, **Pause started** asks you to open Posato to block here too. If a
> schedule could not start because the Mac setup is not finished,
> **Setup required on this Mac** says so. The notification at the end of
> a daily-limit window says how many minutes are left today.
