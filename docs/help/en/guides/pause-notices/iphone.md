---
new_in: "1.9"
screens:
  - id: about-notifications
    reach:
      - { action: tap, query: { id: session_title } }
      - { action: tap, query: { id: about_title } }
    gap: The Pause notifications switch in About Posato has no id, so no step can wait for the screen and no marker can point at the switch in every language.
---

1. Open **Session** and tap the info button at the top to open **About
   Posato**.
2. Under **Notifications**, turn on **Pause notifications**.

   ![About Posato, with the Pause notifications switch](screen:about-notifications)

3. If iOS asks whether Posato may send notifications, allow them.
4. If the switch cannot be turned on and says that notifications are
   turned off for Posato, tap **Open Settings** and turn on notifications
   for Posato there.

> [!only iphone]
> When this iPhone syncs through iCloud, a pause started or ended early
> on your Mac or iPad also arrives here while Posato is closed. The
> notification names no pause set, website, or device. It comes only
> from an Apple device. The notification at the end of a daily-limit
> window does not say how many minutes are left.
