# CTS Gesture 0.4 — custom gestures

Separate companion to CTS Mini 0.2. Register a one-finger swipe (any direction),
a one-finger continuous shape, or a double tap inside the registration screen.
The deliberately registered absolute screen location and normalized path are
saved locally as a private preference. No other input samples are persisted.

Uses the single Samsung sec_touchscreen device via the already verified
Shizuku shell method, with no touch interception, injection, overlay,
accessibility, network or settings writes. The gesture still reaches the
system or foreground app, so avoid existing home/back/scroll actions.
Three recognition tolerances are provided. Monitoring only runs while
explicitly enabled and the device is interactive, unlocked, and upright
portrait as reported by Android. The service can be stopped from its UI
or notification; screen lock/off and rotation pause the input reader.

This release supports one registered gesture at a time, consisting of
one continuous finger path or a double tap. Multitouch and long presses
are intentionally not recognized. Registration is done in an ordinary
app screen; protected system touch areas may not be available.
Physical device behavior still needs verification.
