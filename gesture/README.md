# CTS Gesture 0.3 — direct
Separate companion to CTS Mini 0.2. Samsung one-handed mode must be OFF.
Uses Shizuku shell access to the single Samsung sec_touchscreen device;
detects a short, single-finger downward swipe starting near bottom center.
No input injection, gesture interception, coordinate logs, network, accessibility,
or overlay. Reads input only while the foreground service is enabled and
the screen is interactive, upright portrait, and unlocked (as reported by Android).
Stops the getevent process when paused or stopped. Device path is found by name.
Launches the already installed CTS Mini. No settings are written.
The narrow gesture can still overlap an app's own touch gesture; no system
gesture capture is attempted. Coordinates and thresholds are calibrated to the
user's S26 Ultra example. Physical-device behavior remains experimental.
