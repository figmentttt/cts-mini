# CTS Gesture 0.2
Companion to CTS Mini 0.2 (local.ctsmini). Does not replace that app.
Samsung one-handed gesture and Shizuku must be enabled. Start explicitly.
Uses ordinary ContentObserver registration in the app and a context-free
privileged UserService for verified shell commands. Optional compatibility
mode polls once per 500 ms while the screen is interactive, and sleeps
when the screen is off. No touch overlay, accessibility, network, or
restart on boot. Stops on request or Shizuku loss. Displays actual startup
and disconnection errors, and logs them using CTSGesture tags.
Experimental: actual Samsung Android 17 behavior must be tested.
If killed during the brief one-handed mode toggle, restore it in Settings.
