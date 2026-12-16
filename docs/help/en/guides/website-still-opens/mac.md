---
screens:
  - id: restrictions-notice
    reach:
      - { action: tap, query: { id: session_title } }
    gap: The notice shows only after a pause failed to apply on this Mac. The driver makes that happen with `vm network --state off` during a pause, which the notice follows after about 45 seconds, but that is a host command, and a guide's setup runs inside the guest. The reach would then wait for `action_retry`.
    markers:
      - n: 1
        query: { id: action_retry }
---

1. Open **Session** and check that a pause is running on this Mac. If you
   started it on another device and it is not here, see
   [A pause did not reach another device](guide:pause-not-reached).
2. If Session shows "Restrictions need attention.", click **Retry** {1}.
   Without **Start sessions without the password**, **Retry** asks for an
   administrator's password. If Session shows "Restrictions not active on this Mac.", click **Resume
   restrictions**.

   ![Session with Restrictions need attention and Retry](screen:restrictions-notice)

3. Open **Pause sets** and the set the pause uses, and check that the
   website is in it. It should have no rule to open briefly and no
   daily-limit window open in **Session**.
4. Use Safari or Google Chrome. Posato does not cover Firefox, other
   browsers, or browsers inside other apps.
5. Turn off a VPN or a proxy you set up yourself, and iCloud Private
   Relay. A pause does not start blocking while a VPN or manual proxy is
   on, and Private Relay can get around it.
6. Close the tab and open the website again.

> [!only mac]
> Blocking works only while Posato runs. Closing its window keeps it
> running in the menu bar, but quitting it stops blocking until you open
> Posato and resume. After the Mac sleeps, wakes, or changes network, a
> pause you started yourself can stop blocking until you resume it. If
> **Retry** keeps failing, check the Mac setup in the **This Mac** row of
> Session. The pause page may sometimes not appear even though the website
> stays blocked.
