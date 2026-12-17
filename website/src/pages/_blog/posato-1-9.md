---
title: "Posato 1.9: a daily limit for websites"
description: Give a website a few minutes a day during a pause, block its subdomains on every system, and hear on your iPhone when a pause starts on your Mac.
version: "1.9"
date: 2026-12-17
---

Posato 1.9 lets a website open for a few minutes during a pause, up to a
limit you set for the day. A paused website now covers its subdomains on
every system, and an iPhone hears about a pause started on another Apple
device even while Posato is closed.

![Session on a Mac during a pause, with example.com under Daily limit and its choices of 5, 10, and 15 minutes](screen:mac/session-daily-limit)

Update Posato on all your devices. A device still on Posato 1.8 stops
syncing once another device sets a daily limit or opens a window, shows
**Sync needs attention**, and keeps the website paused. A device on 1.7 or
earlier can stop receiving changes after a device on 1.9 syncs.

## A daily limit for a website

In a pause set, give a website a daily limit of 15, 30, or 45 minutes, 1
hour, or 2 hours. During a pause, Session lists the website under **Daily
limit**, and you open it for 5, 10, or 15 minutes at a time. The whole
window counts as soon as it opens, even if you close the website sooner,
and the total renews at midnight.

![The menu of example.com in a pause set on a Mac, with Daily limit under Open briefly](screen:mac/row-menu)

![The Daily limit choices for example.com on an iPhone, from 15 minutes to 2 hours](screen:iphone/limit-dialog)

Your devices share one total. A window you open on your phone opens the
website on your other devices too once they sync, and the minutes are gone
on all of them. A website
has either a daily limit or an **Open briefly** rule, never both. On a Mac,
**Close now** ends a window early, and the pause page in the browser shows
the minutes left today.

The guide [Give a website a daily limit](guide:daily-limit) shows each step
on your system, and the [limits](/limits/) say how quickly a website closes
again when a window ends.

## Subdomains are paused too

A paused website now covers its `www` name and all its subdomains on the
Mac, Android, Linux, and Windows, as it already did on the iPhone. Pausing
`example.com` also pauses `news.example.com`. A subdomain you list never
covers its parent, and a name that only ends the same way, such as
`notexample.com`, does not match the pause. On Windows a website that
shares an address with a paused one can still be blocked with it.

![A browser on Android showing that news.example.com is paused while the pause set lists only example.com](screen:android/subdomain-paused)

On Linux and Windows, Posato's service now answers the computer's name
lookups during a pause. A paused website gets an address that leads
nowhere, and every other name goes on to the DNS servers the computer
already uses. The service only compares each name with the pause and keeps
no record of the names. If the service stops, names keep resolving, so a stopped
service never cuts you off. The [limits](/limits/) list the setups where
subdomains are not blocked.

## A notice on your iPhone when a pause starts elsewhere

When you start a pause on your Mac or another Apple device, or end one
early, your iPhone can show a notice within about a minute, even while
Posato is in the background or closed. This works for devices that sync
through iCloud, when **Pause notifications** is on, and scheduled pauses
send no notice. The notice is generic and names no pause set,
website, or device, and opening Posato applies the change.

![The notice on an iPhone that a pause started on another device](screen:iphone/pause-notice)

## Steadier pauses on the Mac

When you change the websites of a running pause on the Mac, Posato now
swaps the list in place. Before, it cleared the list first, which left a
fraction of a second in which a paused website could load.

## Help on posato.app

This release also brings [help](help:) to posato.app: guides with the
steps on each system, and answers to common questions.
