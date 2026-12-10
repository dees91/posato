# Execution: `MACOS-025`

- **Brief:** [The macOS helper takes a new configuration without a clear first](../specifications/macos-025-atomic-replacement.md)
- **Status:** `review`
- **Review tier:** `high-risk`
- **Implementer:** Claude
- **Reviewer:** independent agents (plan, security, completed change)
- **Branch:** `macos-025-atomic-replace`
- **Updated:** 2026-12-10

## Plan

Revised after the plan review (R1-R5 below).

1. Add `posato-control proxy-gap`: in a guest during a pause, read the
   system proxy every ~50 ms and request a paused website through it (or
   directly while it is off) without pause; report the stretches with the
   proxy off, the ports, and the loads. `--expect gap|no-gap` asserts:
   `no-gap` needs no off reading, no load, and one port. (The command was
   written before the plan review; it is measurement tooling only.)
2. Demonstrate the gap on the base build (`--vm primary`), `--expect gap`.
3. Test first, then implement, one slice at a time:
   - proxy: one immutable policy (held websites, end, window plans) behind
     a lock; `replacePolicy` swaps it and ends relays to every website the
     new policy blocks in one `queue.sync`, cancels or re-arms the window
     timer; relays are tracked by website always.
   - helper: a new helper-only pipe operation `replaceBrowserDomains` (17)
     with its own capability bit, the configure deadline, and the configure
     payload. It is accepted only while this helper owns an applied Apply
     and runs a domain session; it checks network compatibility and the
     chain of the new websites against the live settings, swaps the policy,
     updates the session's payload, and answers success, phase `applied`,
     the same port. Otherwise it answers failure and changes nothing. Plain
     configure stays refused while an Apply is owned; the daemon rejects
     the new operation as it rejects every helper-only one.
   - JVM: `MacOsBrowserDomainEnforcer.start` accepts a configure only in
     phase `idle`; `replace` accepts only success, `applied`, a non-zero
     port. `JvmSessionEnforcement.replace`, when websites are held and the
     request has websites, replaces them in place and then configures or
     clears applications in place; an application failure clears both and
     reports `FAILED`; a refusal or exception falls back to clear and apply.
     Other cases keep clear and apply. `GatedEnforcementPort.replace` calls
     the delegate's `replace` inside its permit and records what it holds.
4. Draft the ADR 0004 amendment and the T-07/T-08 notes (`agent-delegated`):
   a replacement is not an Apply and needs no grant, with the trade-offs;
   fix the TARGETS-013 sentence on a failed replacement. Independent
   security review; resolve findings.
5. Rerun the probe after the fix (`--expect no-gap`) on `primary` and
   `ventura`, adding a website during a manual pause and ending a manual
   pause early inside a running schedule; observe the added website blocked
   and a removed one loading.
6. Completed-change review, `./gradlew quality`, wiki (macOS enforcement
   topic incl. the 2026-09-05 and Composed pauses paragraphs, idea 25),
   one wiki-log entry, closeout.

Kept on clear and apply: Retry, a lost poll, and reconcile, which re-apply
from an uncertain state.

Failure inventory for isolated tests (E2E cannot time these reliably): a
tunnel to a website added by the replacement survives it; a policy without
plans keeps a window timer; a replacement outside an owned Apply, or a
plain configure inside one, is accepted; the application treats a refusal
as success or skips the clear-and-apply fallback; an in-place success still
sends Apply (a prompt); the application part failing after an in-place
website replacement leaves a half-held pause reported as applied.

## High-risk plan review

- **Verdict:** `changes-required`, then folded into the plan above.
- **Required:** R1 an explicit replace operation, plain configure still
  refused, `start` only from `idle`; R2 one policy snapshot swapped with the
  relay sweep, timer cancel, session payload; R3 the amendment states that
  a replacement is not an Apply and needs no grant, with the revoked-grant
  and no-grant trade-offs for the maintainer, and fixes the TARGETS-013
  sentence; R4 the probe asserts; R5 the JVM cases in full.
- **Resolution:** all five in the plan; Recommended schedule hand-over run
  and isolated tests taken; threat-model notes drafted for confirmation.

## Result

- The helper takes a running pause's websites through Replace on the live
  listener; the application uses it for set edits, schedule updates, and
  hand-overs, and clears and applies on a refusal. `start` accepts only an
  idle helper. ADR 0004 amendment and threat-model note drafted
  `agent-delegated`.
- The first fixed E2E run still showed the gap: Replace reused the new
  session's compatibility check, whose overlay fact reads Posato's own
  proxy as a conflict, so every Replace was refused. That run is the failing
  regression for the fix; the chain check against live settings covers it.
- Deviation: the isolated tests were shown red before their slices, but
  the E2E "before" run came after the implementation existed; it used a
  package built from the base product code (`7bb12986`) with the new probe.

## Completed-change review

- **Verdict:** `changes-required`, resolved.
- **Required:** R1 `agent-delegated` text in ADR 0004 and the threat model:
  kept there by the coordinator's instruction; the maintainer confirmed
  both on 2026-12-10, and they are now `user-confirmed`. R2
  evidence at head: primary and ventura verified at `37ccdf3f`.
- **Recommended taken:** 3 a failed lift of applications after an in-place
  replacement no longer lifts everything (test shown red first); 4 the ADR
  timeout sentence; 5 `no-gap` fails on a watcher that stopped or slowed,
  and the bounded wait precedes the read. Optional 6-9 declined:
  `BrowserDomainReplacing` lets isolated tests reach the owned-Apply gate
  E2E cannot; the others are cosmetic.

## Verification

| Check run | Result | Evidence |
| --- | --- | --- |
| `proxy-gap --expect gap`, base build, set edit in a manual pause, primary line | gap: 2 readings off (~0.28 s), port 59902 to 59903, 1 load | run `20261210-202409-14b9` |
| `proxy-gap --expect no-gap`, first fix, same steps | failed: same gap (Replace refused) | run `20261210-202719-cd0b` |
| `proxy-gap --expect no-gap`, fixed build, same steps | pass: 918 readings, 0 off, one port, 0 loads, 7265 requests paused | run `20261210-203057-2b16` |
| `observe --expect blocked` on the added website | pass | run `20261210-203124-a33f` |
| Swift helper tests (`swift test`) | 263 pass | local |
| `./gradlew quality` at `fbd54eca` | pass | local |
| `:desktopApp:test`, `:shared:jvmTest`, `qualityLint` | pass | local |
| `./gradlew quality` on the rebased tip (`2c1bfc7f`, same product tree as the head) | pass | local |
| Head `37ccdf3f`, primary: `proxy-gap --expect no-gap` on a website in both claims across a set edit in a manual pause, a schedule starting inside it, and the manual end handing back to the schedule | pass: 3669 readings, 0 off, one port, 0 loads; afterwards the manual-only website allowed and the schedule's blocked | runs `20261210-222156-c4a9`, `20261210-222723-2aa7`, `20261210-222724-84d3` |
| Head `37ccdf3f`, ventura (x86-64 under Rosetta): `proxy-gap --expect no-gap` across a set edit in a manual pause, then `observe` the added website | pass: 448 readings, 0 off, one port, 0 loads; added website blocked | runs `20261210-223439-147b`, `20261210-223551-9b96` |

## Blockers and accepted risks

- Disk blocked the head runs for a while; once space was freed, the head
  (`37ccdf3f`) was verified on primary and ventura.
- Security review: pass; R1 (fuller residual) and R2 (a timed-out Replace
  ends the pause first) taken into the amendment; O1-O3 declined (O1 and
  O3 predate the change, O2 affects only the opening time shown).
- The ventura line ran a development package built with
  `ORG_GRADLE_PROJECT_posatoMacOsArchitecture=x86_64` and
  `ORG_GRADLE_PROJECT_posatoMacOsAllowRosetta=true` through
  `posato-control build`; no notarized candidate was needed.

## Final

- **Status:** `review`
- **Outcome:** a change during a running Mac pause no longer turns the
  system proxy off; verified on primary and ventura at the head, with the
  schedule hand-over; ADR 0004 amendment and threat-model note
  `user-confirmed` (2026-12-10).
