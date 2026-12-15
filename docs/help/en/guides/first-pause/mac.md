---
screens:
  - id: set-websites
    setup:
      - flow set --name Work --website example.com --make-default
    reach:
      - { action: tap, query: { id: nav_pause_sets } }
      - { action: tap, query: { id: action_back_to_pause_sets }, optional: true, timeoutSeconds: 3 }
      - { action: tap, query: { textContains: "Work,", role: button } }
      - { action: waitFor, state: exists, query: { id: targets_search } }
    markers:
      - n: 1
        query: { id: action_add_short }
  - id: session-length
    setup:
      - flow set --name Work --website example.com --make-default
    reach:
      - { action: tap, query: { id: session_title } }
      - { action: tap, query: { id: action_start_a_session } }
      - { action: waitFor, state: exists, query: { id: session_setup_continue } }
    markers:
      - n: 2
        query: { id: session_preset_1_h }
      - n: 3
        query: { id: session_setup_continue }
  - id: review
    setup:
      - flow set --name Work --website example.com --make-default
    reach:
      - { action: tap, query: { id: session_title } }
      - { action: tap, query: { id: action_start_a_session } }
      - { action: waitFor, state: exists, query: { id: session_setup_continue } }
      - { action: scrollTo, query: { id: session_setup_continue } }
      - { action: tap, query: { id: session_preset_1_h } }
      - { action: tap, query: { id: session_setup_continue } }
      - { action: scrollTo, query: { id: action_start_this_pause } }
      - { action: waitFor, state: exists, query: { id: action_start_this_pause } }
    markers:
      - n: 4
        query: { id: action_start_this_pause }
---

1. Open **Pause sets** and the set you want to pause.
2. Type a website in **Add websites** and click **Add** {1}. To add
   several at once, paste them into the field.

   ![The Work set with example.com, and the Add websites field](screen:set-websites)

3. Open **Session** and click **Start a session**.
4. Under **Pause set**, choose the set. Choose a length, such as **1 h**
   {2}, or set the hours and minutes yourself, then click **Review
   session** {3}.

   ![Session length, with the quick lengths and Review session](screen:session-length)

5. Check what the pause covers and when it ends, then click **Start this
   pause** {4}. Session then shows when the pause ends and **End session
   early**.

   ![Review session for the Work set, with Start this pause](screen:review)

> [!only mac]
> Until the one-time setup is finished, Session shows **Finish setup**
> in place of **Start a session**. [Approve the background
> helper](guide:mac-setup) explains the setup.
