# Websites

Websites stores canonical exact domains. A person can add one domain or paste
a batch of domains and HTTP(S) URLs, search the saved list, edit or remove rows,
and leave an unfinished draft while visiting Session. Session-driven blocking
is covered by the session recipes; saved websites synchronize across linked
devices joined to one workspace (see Sync with iCloud).

## Sub-features

- `website-add` saves all valid unique entries in one revision. Each saved
  host also pauses its `www` variant and every subdomain through matching
  (`TARGETS-014`; a saved subdomain does not pause its parent); the list
  still shows one row.
- `website-batch` discards URL paths, queries, and fragments before storage;
  reports added/duplicate counts and retains rejected entries in the draft.
- `website-draft` keeps newer text when an earlier save completes, keeps the
  whole draft on save failure, and retains it across in-app navigation. An
  edit left unfinished shows "Your unfinished website edit is still here"
  with **Resume website edit**, and row actions stay off until it is resumed.
- `website-search` filters without altering the add draft and resets list position.
- `website-edit` opens the editor with a tap on the row on every target (also
  **Edit** in the row menu), then Save changes and Cancel; on iOS a swipe
  also reveals Remove.
- `website-remove` removes only the selected row.
- `website-persist` reads saved domains after relaunch; drafts are not persisted.
- `website-long-list` reaches offscreen rows without expanding Session's summary.

## How to get to it (user POV)

- Choose Pause sets in the bottom navigation or the sidebar, then open a set;
  or press **Add or edit websites** on Session, which opens the chosen set's
  websites.
- Websites is initially selected. Add websites is the primary field, with Add
  inside it; Return submits, Shift-Return inserts a line break on desktop.
- Search temporarily replaces the add field; Back to adding restores its draft.
- Tap Done to dismiss the keyboard. Open a row's ellipsis for Edit, **Open
  briefly…**, **Daily limit…**, or Remove (on iOS a left swipe also shows
  Remove, **Open briefly…**, and **Daily limit…**); the rules are in
  [Pause sets](./pause-sets.md).

## Driving it with posato-control

Preconditions:

- Launch through the CLI, require doctor to pass, open Pause sets and the set, and wait
  for Search. Select `--text-contains Websites --role button` if Apps is open.
- Reserve `example.com`, `example.org`, and `design-proof-01.example` through
  `design-proof-50.example` for the matching fixture; do not remove pre-existing
  user rows with these names. Record existing data before a mutation.
- The edit fixture additionally reserves `edit-proof.example` and
  `changed-proof.example`; start with neither present and a short visible list.

- **Add:** `$PC type -t <target> --role textField --input example.com --clear --submit`,
  then `$PC tap -t <target> --text Done --role button`. Expect one SQL row
  and the caption "Also pauses www.example.com" under the row (shown only
  while `www.example.com` is not a saved row of its own). Run the add-website
  fixture for a complete sequence with screenshot, snapshot, and real scrollTo.
- **Batch and long list:** `$PC run -t <target> --scenario tools/posato-control/fixtures/scenarios/website-batch-list.json`.
  It leaves the rejected `invalid` text in the field, reaches both list ends,
  filters one row, and verifies the draft after switching destinations.
- **Edit:** `$PC tap -t <target> --id targets_website_menu --role button`
  (with several rows add `--near-text "More actions for example.com"
  --near-role button`), then
  `$PC tap -t <target> --id action_edit --role button`.
  Type `example.org` with `--role textField --clear --submit`; expect the
  renamed row. Cancel instead leaves the saved row unchanged.
- **Editor and keyboard regression:** Run `website-edit.json` on a small iPhone
  with its software keyboard. On the Mac it stops at its row tap, because a
  desktop row reads `<domain>, Also pauses www.<domain>` (`observed`
  2026-12-08), so drive the Edit bullet above there. The fixture captures visible Save
  changes while typing, checks draft retention and Cancel, reads the saved edit
  after relaunch, removes its fixture, and confirms cleanup after another relaunch.
- **Search:** `$PC tap -t <target> --text Search --role button`, then
  `$PC type -t <target> --role textField --input example --clear`.
  Capture the filtered list; `$PC tap -t <target> --text "Back to adding" --role button`
  returns to the original draft.
- **Persist:** Relaunch without fresh, open Pause sets and the set again, and scrollTo
  the saved row. Off the iPhone also use
  `$PC db query -t <target> --sql "select canonical_domain from local_pause_set_domain"`.
  The database contains domains, never the submitted URL path/query/fragment.
  After a fresh launch or reset, run `first-install-skip.json` first (see
  [First install](./onboarding.md)).
- **Remove:** Open the row's `targets_website_menu`, then `action_remove`.
  On iOS a `swipeLeft` on `example.org`, then `Remove`, also removes it. Wait for that domain to be absent. The remove-website fixtures
  remove `example.com`; the `-desktop` variants also run with `-t android`,
  `-t linux`, and `-t windows`.
- **Subdomains (Mac and Android):** pause a set with `badssl.com`,
  `foo.example.com`, and `ample.com`. During the pause `$PC observe -t
  desktop --vm primary` (or `-t android`) `--expect blocked` with
  `--website http://badssl.com/`, `http://www.badssl.com/`,
  `http://http.badssl.com/`, `http://a.b.badssl.com/`,
  `http://foo.example.com/`, and `http://bar.foo.example.com/`, and
  `--expect allowed` with `http://example.com/` (parent of a listed
  subdomain and suffix sibling of `ample.com`) and `http://www.example.com/`;
  after the end `http://http.badssl.com/` is allowed. These allowed hosts
  answer plain HTTP 200, which `observe` needs on the Mac. On the Mac also
  open `https://http.badssl.com/` in Safari and Chrome, answer Automation
  with `vm prompt automation-allow`, bring the browser forward (Posato
  activates itself after writing the page), and wait for "This site is":
  the page reads "This site is paused until HH:MM" over two lines.
- **Restore batch:** Run `website-batch-list-cleanup.json` from Websites on iOS
  (it removes with swipes) or `website-batch-list-cleanup-desktop.json`
  elsewhere (it removes through each row's `targets_website_menu`).
  It removes only the 50 fixture domains. Confirm
  their absence using a database query or relaunch read-back on iPhone.

## Gotchas

- Return keeps focus deliberately; Done, switching category, and Search /
  Back to adding clear it. Do not relaunch just to hide the keyboard.
- Batch limits are 65,536 UTF-16 code units overall, 1,024 per trimmed entry,
  and 1,024 unique stored domains. Credentials, unsupported schemes, IPs,
  wildcards, invalid hosts, and capacity overflow are rejected. To reach the
  domain limit on the Mac, type about 100 domains per `type` call: a desktop
  step that runs longer than 120 s fails with "posato-ax-bridge did not finish".
- Duplicate entries are acknowledged, not added again. Empty separators are
  ignored; empty input does not submit.
- Failed or conflicting writes must not clear the draft. Reload after a
  revision conflict before retrying. A late acknowledgement must not erase
  text entered after submission.
- Lazy rows outside the viewport are absent from accessibility snapshots.
  Use scrollTo before opening their menu with
  `query.within: {"text":"Saved websites","role":"group"}`;
  find/wait do not move the list. Allow up to 90 seconds for a long list when
  the retained starting position requires reaching the end before reversing.
- Do not run another foreground automation while desktop text is being typed.
  Clean up with the same row controls, not a reset.
