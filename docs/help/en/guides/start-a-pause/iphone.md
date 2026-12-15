---
screens:
  - id: session-length
    setup:
      - flow set --name Work --website example.com
    reach:
      - { action: tap, query: { id: session_title } }
      - { action: tap, query: { id: action_start_a_session } }
      - { action: waitFor, state: exists, query: { id: session_setup_continue } }
      - { action: scrollTo, query: { id: session_setup_continue } }
    markers:
      - n: 1
        query: { id: session_preset_1_h }
      - n: 2
        query: { id: session_setup_continue }
  - id: session-active
    setup:
      - flow set --name Work --website example.com
      - flow session --set Work --minutes 60
    reach:
      - { action: tap, query: { id: session_title } }
      - { action: waitFor, state: exists, query: { id: action_end_session_early } }
    markers:
      - n: 3
        query: { id: action_end_session_early }
---

1. Open **Session** and tap **Start a session**.
2. Under **Pause set**, choose the set. Choose a length, such as **1h**
   {1}, or **Until end of day**, or set the hours and minutes yourself.
   Then tap **Review session** {2}.

   ![Session length, with the quick lengths and Review session](screen:session-length)

3. Check what the pause covers and when it ends, then tap **Start this
   pause**.
4. To end the pause sooner, open **Session** and tap **End session early**
   {3}.

   ![Session during a pause, with End session early](screen:session-active)

5. When Posato asks **Ready to return?**, tap **End session**. To keep
   going, tap **Keep this pause** instead.
6. A pause that a schedule started has **End early** in place of **End
   session early**. Tap it, then tap **End pause**.

> [!only iphone]
> The hours and minutes wheel goes up to 23 hours 59 minutes. For a
> pause that ends at midnight, choose **Until end of day**.
