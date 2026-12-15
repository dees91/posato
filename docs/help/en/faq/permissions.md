---
question: Why does Posato need these permissions?
topic: installation-and-permissions
order: 1
---

Each system lets an app pause websites and other apps only through one
kind of access, so Posato asks for that and nothing more. It pauses nothing
until you start a pause or a schedule you set begins.

> [!only iphone]
> Posato uses Apple's Screen Time and never receives your app names or
> usage. [Allow Screen Time](guide:screen-time) explains it.

> [!only mac]
> A background helper does the blocking, approved once in System Settings
> and by an administrator. Safari and Chrome may also ask for Automation,
> so Posato can show its pause page in the tab. See
> [the one-time setup](guide:mac-setup) and
> [the Automation permission](guide:mac-automation).

> [!only android]
> Posato needs a local VPN for websites, usage access and display over
> other apps for apps, and notifications and exact alarms for pauses and
> schedules that run while it is closed. See
> [the Android permissions](guide:android-permissions).

> [!only linux]
> Posato installs a pausing service once, with your password. See
> [the Posato system service](guide:linux-service).

> [!only windows]
> The installer sets up a pausing service with administrator approval. See
> [the installer warning and Smart App Control](guide:windows-installer).
