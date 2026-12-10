# Execution: `MACOS-025`

- **Brief:** [The macOS helper takes a new configuration without a clear first](../specifications/macos-025-atomic-replacement.md)
- **Status:** `active`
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

- Pending.

## Completed-change review

- **Verdict:** `pending`

## Verification

| Check run | Result | Evidence |
| --- | --- | --- |
| Pending | | |

## Blockers and accepted risks

- None yet.

## Final

- **Status:** `active`
- **Outcome:** pending
