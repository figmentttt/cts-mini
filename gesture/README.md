# CTS Gesture 0.1
Companion to CTS Mini 0.2 (local.ctsmini). Does not change or replace CTS Mini.
Requires Samsung one-handed mode (gesture) and a running Shizuku v13+ server.
Start monitoring explicitly; allow the Shizuku request and optionally notifications.
Swipe down from bottom center. The shell-side ContentObserver detects the rising
edge of Settings.System.any_screen_running. It briefly disables and restores
any_screen_enabled, waits for any_screen_running=0, then launches CTS Mini.
No touch overlay, accessibility service, network, periodic background polling,
or restart on boot. Foreground notification/activity provides stop control.
Experimental: the actual Android 17 / One UI device behavior is not yet tested.
If killed during the very brief toggle, re-enable one-handed mode in Settings.
