---
title: "Posato 1.8: sync in seconds, even with a long history"
description: Changes reach your other devices within seconds, a long history no longer slows sync, and every button shows that it is working.
version: "1.8"
date: 2026-12-09
---

Posato 1.8 is about sync. A workspace that has been in use for months now
syncs as quickly as a new one, and changes reach your other devices within
seconds instead of minutes.

![Session on a Mac after Sync now, saying that this device finished syncing just now](screen:mac/sync-finished)

## Changes arrive within seconds

A device with Posato open checks for changes about every 10 seconds. So
does a computer where Posato keeps running with its window closed, such as
a Mac with Posato in the menu bar. A change through iCloud usually arrives
within seconds. A change through a sync folder usually arrives within
seconds of the folder service delivering it. Before 1.8, a Mac with its
window closed could wait up to 30 minutes, and an iPhone with Posato open
did not see a change until you opened Posato again.

Sync is still best effort: a closed app or a sleeping device catches up
later. The [limits](/limits/) say when a change reaches each system.

## A long history no longer slows sync

Saving a change and receiving one no longer take longer as the history
grows, and each device keeps a compact summary of older changes instead of
every one. A new device also joins an iCloud workspace with a long history
much faster. In a test on an iPhone, joining a workspace with about 2,000
changes took under 30 seconds, where it had taken more than 30 minutes.

With a long history, **Sync with iCloud** now links a Mac or an iPhone in
one press, and **Remove workspace** on an iPhone finishes in one press. If
linking stops partway, Posato tells you to choose **Sync with iCloud**
again. The guides on [syncing an iPhone and a Mac](guide:sync-iphone-and-mac)
and on [removing a workspace](guide:remove-workspace) walk through both.

![The iCloud row in Session on an iPhone, linked to a workspace with a long history](screen:iphone/sync-linked)

## Every button shows that it is working

On every system, a button shows while its action runs and ignores a second
press. When something fails, Posato says what went wrong and what to do
next. **Sync now** reports when the sync finished or why it failed, and
**Remove workspace** confirms that the workspace is gone. If you see **Sync
needs attention**, the guide [Sync needs attention](guide:sync-needs-attention)
says what to do.

![Sync now on a Mac while it runs, with an activity indicator and the word Syncing](screen:mac/sync-running)
