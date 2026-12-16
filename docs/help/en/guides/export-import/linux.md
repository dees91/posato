---
screens:
  - id: menu
    setup:
      - flow set --name Work --website example.com --website example.org
    reach:
      - { action: tap, query: { id: nav_pause_sets } }
      - { action: tap, query: { id: action_back_to_pause_sets }, optional: true, timeoutSeconds: 3 }
      - { action: waitFor, state: exists, query: { id: action_new_set } }
      - { action: tap, query: { id: action_more_pause_sets } }
      - { action: waitFor, state: exists, query: { id: action_export_pause_sets } }
    markers:
      - n: 1
        query: { id: action_export_pause_sets }
  - id: export
    setup:
      - flow set --name Work --website example.com --website example.org
    reach:
      - { action: tap, query: { id: nav_pause_sets } }
      - { action: tap, query: { id: action_back_to_pause_sets }, optional: true, timeoutSeconds: 3 }
      - { action: waitFor, state: exists, query: { id: action_new_set } }
      - { action: tap, query: { id: action_more_pause_sets } }
      - { action: waitFor, state: exists, query: { id: action_export_pause_sets } }
      - { action: tap, query: { id: action_export_pause_sets } }
      - { action: waitFor, state: exists, query: { id: action_export_file } }
    markers:
      - n: 2
        query: { id: action_export_file }
---

1. Open **Pause sets**, click the menu button beside **New set**, and choose
   **Export pause sets…** {1}.

   ![The menu beside New set with Export pause sets and Import](screen:menu)

2. To protect the file, turn on **Protect with a code**. Then click
   **Export file…** {2}.

   ![The Export pause sets dialog with Protect with a code](screen:export)

3. Choose where to save the file and click **Save**.
4. **Exported** confirms the file. With a code, it also shows the code,
   once: note it before you click **OK**.
5. On the other device, open **Pause sets**, click the menu button beside
   **New set**, choose **Import…**, and choose the file. For a protected
   file, type the code and click **Open**.
6. Choose how to import. **Add to my pause sets** keeps everything on this
   device and adds what the file has, with **Combine sets with the same
   name** or **Keep them separate**. **Replace my pause sets** replaces your
   sets and schedules on this device with the file's. Then click
   **Import**, or **Replace**.
7. **Imported** says what changed. Click **Turn on imported schedules** to
   switch them on now, or turn them on later in **Schedules**. Then click
   **Done**.

A replace is refused while a running pause uses a set or schedule it
would remove; you can replace after the pause ends.

