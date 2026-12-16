---
screens:
  - id: set-websites
    setup:
      - flow set --name Work --website example.com
    reach:
      - { action: tap, query: { id: nav_pause_sets } }
      - { action: tap, query: { id: pause_set_row, textContains: "Work," } }
      - { action: waitFor, state: exists, query: { id: targets_search } }
    markers:
      - n: 1
        query: { id: action_add_short }
  - id: session-length
    setup:
      - flow set --name Work --website example.com
    reach:
      - { action: tap, query: { id: session_title } }
      - { action: tap, query: { id: action_start_a_session } }
      - { action: waitFor, state: exists, query: { id: session_setup_continue } }
      - { action: scrollTo, query: { id: session_setup_continue } }
    markers:
      - n: 2
        query: { id: session_preset_1_h }
      - n: 3
        query: { id: session_setup_continue }
  - id: review
    setup:
      - flow set --name Work --website example.com
    gap: On the iPhone `flow set --make-default` does not find the set's menu, and the Pause set picker has no id, so no step makes Work the set under review in every language. The reach works once either exists.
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
2. Type a website in **Add websites** and tap **Add** {1}. To add several
   at once, paste them into the field.

   ![The Work set with example.com, and the Add websites field](screen:set-websites)

3. Open **Session** and tap **Start a session**.
4. Under **Pause set**, choose the set. Choose a length, such as **1h**
   {2}, or set the hours and minutes yourself, then tap **Review session**
   {3}.

   ![Session length, with the quick lengths and Review session](screen:session-length)

5. Check what the pause covers and when it ends, then tap **Start this
   pause** {4}. Session then shows when the pause ends and **End session
   early**.

   ![Review session for the Work set, with Start this pause](screen:review)

> [!only iphone]
> Posato pauses websites and apps through Screen Time. If you skipped
> Screen Time access during setup, open a set's **Apps** tab and tap
> **Choose apps** to allow it, as [Allow Screen Time](guide:screen-time)
> describes.
