---
screens:
  - id: session-length
    setup:
      - flow set --name Work --website example.com --make-default
    reach:
      - { action: tap, query: { id: session_title } }
      - { action: tap, query: { id: action_start_a_session } }
      - { action: waitFor, state: exists, query: { id: session_setup_continue } }
    markers:
      - n: 1
        query: { id: session_preset_1_h }
      - n: 2
        query: { id: session_setup_continue }
  - id: session-active
    setup:
      - flow set --name Work --website example.com --make-default
      - flow session --set Work --minutes 60
    reach:
      - { action: tap, query: { id: session_title } }
      - { action: waitFor, state: exists, query: { id: action_end_session_early } }
    markers:
      - n: 3
        query: { id: action_end_session_early }
  - id: end-question
    setup:
      - flow set --name Work --website example.com --make-default
      - flow session --set Work --minutes 60
    reach:
      - { action: tap, query: { id: session_title } }
      - { action: tap, query: { id: action_end_session_early } }
      - { action: waitFor, state: exists, query: { id: action_confirm_end_session } }
    markers:
      - n: 4
        query: { id: action_confirm_end_session }
---

1. Open **Session** and click **Start a session**.
2. Under **Pause set**, choose the set. Choose a length, such as **1 h**
   {1}, or **Until end of day**, or set the hours and minutes yourself.
   Then click **Review session** {2}.

   ![Session length, with the quick lengths and Review session](screen:session-length)

3. Check what the pause covers and when it ends, then click **Start this
   pause**.
4. To end the pause sooner, open **Session** and click **End session
   early** {3}.

   ![Session during a pause, with End session early](screen:session-active)

5. When Posato asks **Ready to return?**, click **End session** {4}. To
   keep going, click **Keep this pause** instead.

   ![The question Ready to return?, with End session and Keep this pause](screen:end-question)

6. A pause that a schedule started has **End early** in place of **End
   session early**. Click it, then click **End pause**.

> [!only linux]
> With the window closed, the Posato status icon has **Start a
> session…** and **End session early…** too, where the desktop shows
> status icons.
