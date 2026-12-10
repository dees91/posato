# Execution: `SYNC-030`

- **Brief:** [../specifications/sync-030-checkpoint-writing.md](../specifications/sync-030-checkpoint-writing.md)
- **Status:** `done`
- **Review tier:** `high-risk`
- **Implementer:** Claude
- **Reviewer:** independent subagent (plan and completed change)
- **Branch:** `sync-030-checkpoint-writing`
- **Updated:** 2026-12-10

## Plan

1. **Builds.** iOS Debug and `--verification-seams` Mac builds of the
   current code at 1.8.0 (`I-main`, `D-main`) and at a local, uncommitted
   `MARKETING_VERSION = 1.9.0` (`I-1.9`, `D-1.9`); an iOS Debug build of
   tag `v1.8.0` (`I-1.8`). Each version read before use.
2. **Workspace 1, the Mac writes:** `D-1.9` links with 3 websites; a fresh
   `I-1.8` joins by the walk and authors `w1-a`; the Mac compacts, imports
   150 domains, and writes by version alone (`AC-04`, `AC-05`); `I-1.8`
   receives past the chunks and authors `w1-b`; fresh `I-1.8` and `I-main`
   installs join from the checkpoint (`AC-01`, `AC-03`); removal, `stats`,
   `delete-zone`.
3. **Workspace 2, the iPhone writes:** `D-main` links and imports 150
   domains (gate closed), destroyed keeping the workspace; a fresh `I-main`
   joins and authors `w2-a`; `I-1.9` installed over it authors `w2-b` and
   writes (`AC-02`, `AC-05`); a fresh `D-main` joins; removal from the
   iPhone, `stats`, `delete-zone`.
4. **1.9.0 decision**, **fixes** with a failing regression first, and
   **docs** (sync wiki topic, sync map, `releasing.md`).

## High-risk plan review

- **First review:** changes-required (independent subagent, 2026-12-10),
  no Critical. Required, resolved in the plan: R1, the iPhone writer must
  be a 1.9.0 upgrade of an install that authored at 1.8.0, so a write
  meets an earlier incarnation; R2, a walk joiner that never authored logs
  `NOT_AUTHORED`, so `I-1.8` authors first; R3, the mixed-version case (a
  1.8.0 author before and after a 1.9 checkpoint). Recommended, taken: the
  base shown before the writing pass, `stats` after removal, the iPhone
  removing in workspace 2, a wider 1.9.0 decision, versions read first.
- **Second review:** approved on `849a0785`; its two recommendations
  (no retirement claim without an observable, record which pass wrote)
  are taken.

## Result

- **Stale premise.** The roadmap row and the sync wiki topic called the
  phase 2b iPhone legs open, but the phase 2b record shows both passed on
  2026-12-08 on the #263 head (runs `20261208-115703-460a` to
  `20261208-123145-52bf`), before compaction (#265) and `SYNC-027`
  (#264). This row repeats them on the current code; the wiki is
  corrected.
- **Every leg passed; no defect found, so no product code changed.** A
  1.8.0 build receives past checkpoint chunks, keeps publishing, and joins
  from a checkpoint the current code wrote, also one sealed by a compacted
  replica and carrying a 1.8.0 author's operations before and after it.
- **Decision (`AC-05`, `agent-delegated` under the maintainer's
  authorization of 2026-12-10): 1.9.0 needs nothing in code beyond its
  version.** With 1.9.0 the gate opened without the switch on the Mac
  (2.3, `jpackage.app-version`) and on the iPhone (3.3, an upgrade from a
  1.8.0 install that had authored), and `verifyCheckpointReleaseGate`
  passes. Checkpoints reuse the bundle record type, so the Production
  schema needs no change; folder desktops pass the gate and stop at
  `UNSUPPORTED`; Android passes no gate value. One release step follows:
  devices on 1.7.x or earlier stop receiving once a 1.9 device writes
  (design 4.3), so `releasing.md` step 2 now asks the 1.9.0 notes to say
  "Update Posato on your other devices to keep them in sync."
## Completed-change review

- **Verdict:** pending

## Verification

Devices: `--line primary` Tart clones of `--verification-seams` packages,
the test iPhone, CloudKit Development, the test Apple Account. Builds
checked before use: `I-1.8` reports 1.8.0 on the phone, `I-main` 1.8.0,
`I-1.9` 1.9.0, `D-1.9` and `D-main` carry `jpackage.app-version` 1.9.0
and 1.8.0. `./gradlew verifyCheckpointReleaseGate` with the local 1.9.0
version: passed.

Workspace 1 (the Mac writes; 2026-12-10):

| Step | Result | Runs |
|---|---|---|
| 2.1 Zone before; `D-1.9` clone links with set `Base` (3 websites) | zone empty (0 changes); 6 accepted, no attempt day | `20261210-161538-c454`, `20261210-161554-0fa6`, `20261210-161605-b1bd`, `20261210-161654-0d39` |
| 2.2 Fresh `I-1.8` joins by the walk, authors `w1-a` | `GATED allowed=false authored=true ... merged=false` | `20261210-161707-0e50`, `20261210-161709-5423`, `20261210-161818-eeb8` |
| 2.3 Mac relaunched with the compaction switch | base row, 0 accepted, no attempt day (before and after a later pass) | `20261210-161845-f827`, `20261210-161857-92fe`, `20261210-161904-dd8a` |
| 2.3 Import of 150 domains; the pass after the last pending bundle writes | attempt day 20797 and a known horizon, no switch for writing (gate open by version); two own authors (the relaunch's incarnation); the iPhone's `w1-a` present (154 domains) | `20261210-161906-9422`, `20261210-162205-8565`, `20261210-162213-97b7` |
| 2.4 The linked `I-1.8` receives past the chunks, then authors `w1-b` | `accepted=161` after the write, no attention state; `w1-b` on the compacted Mac within 35 s | `20261210-162506-c34b`, `20261210-162540-e861`, `20261210-162556-1d84` |
| 2.5 Fresh `I-1.8` joins | `merged=true`; `Base`, `Import1`, `w1-a`, `w1-b` shown; 5.8 s from the press to completed | `20261210-162632-4979`, `20261210-162633-b2b2`, `20261210-162804-1d05` |
| 2.6 Fresh `I-main` (compaction switch) joins | `merged=true`, then `local compaction: COMPACTED`; same content; 6.0 s | `20261210-162821-f5e2`, `20261210-162822-ccc6`, `20261210-162926-e608` |
| 2.7 Cleanup | iPhone uninstalled; Mac removal; then 169 changes, 0 live (heads and chunks removed by removal); `delete-zone`, `zone-absent`; clone destroyed | `20261210-163003-2795`, `20261210-163005-92a2`, `20261210-163040-5cea`, `20261210-163050-db1e`, `20261210-163056-1ebf`, `20261210-163059-e5c0` |

Workspace 2 (the iPhone writes; 2026-12-10):

| Step | Result | Runs |
|---|---|---|
| 3.1 Zone before; `D-main` clone links, imports 150 domains | zone absent; 153 accepted, nothing pending, no attempt day: the gate held at 1.8.0; destroyed keeping the workspace | `20261210-163708-4512`, `20261210-164713-ff65`, `20261210-164747-28be`, `20261210-165113-610a`, `20261210-165122-cf9d` |
| 3.2 Fresh `I-main` without a switch joins by the walk, authors `w2-a` | `GATED allowed=false authored=true ... accepted=156` | `20261210-165130-b7e6`, `20261210-165132-f32f`, `20261210-165232-209c` |
| 3.3 `I-1.9` installed over it, data kept, no switch, authors `w2-b` | `NOT_AUTHORED allowed=true` before the edit, then `WRITTEN allowed=true authored=true seal=ready accepted=158` | `20261210-165309-8827`, `20261210-165311-6a41` |
| 3.4 Fresh `D-main` clone joins | one merged checkpoint row, 2 accepted bundles after it, 152 domains with `w2-a` and `w2-b`; `flow icloud link` 20.2 s in all | `20261210-165623-aebc`, `20261210-165655-efc7`, `20261210-165656-6920` |
| 3.5 Removal from the iPhone, then the Mac; cleanup | removed (`20261210-165855-4a4b`); Mac removal in one press; 162 changes, 0 live; `delete-zone`, `zone-absent`; clone destroyed; Posato uninstalled from the iPhone | `20261210-165849-8acb`, `20261210-165912-f7ab`, `20261210-165943-ac13`, `20261210-165948-3a62`, `20261210-165954-6fd3`, `20261210-165956-769a`, `20261210-170004-ce45` |

## Blockers and accepted risks

- Two blockers on 2026-12-10, both cleared the same day: host disk below
  the 20 GB reserve (`vm create`, run `20261210-140733-a3bd`; the
  maintainer freed another project's caches), and the test iPhone's UI
  automation (`DEVICE_AUTOMATION_LOCKED`, runs `20261210-142729-6e3a`,
  `20261210-142918-3089`, while another session held the phone). The
  first workspace attempt was cleaned up and the legs restarted from 2.1.
- Retirement of the iPhone's first incarnation in 3.3 is not observable
  on the devices (the iPhone's database is unreadable and the Mac stores
  no merged author list); it stays proven by the phase 2b tests.

## Final

- **Status:** `done`
- **Outcome:** met; writing turns on with the 1.9.0 version bump
