# Marker Tracking Lab for Android — v0.1.0 candidate
This installable candidate uses Android Camera2 for capture and continuous flashlight requests. Its offline WebView bundles the exact v0.1.4 detection and tracking engine and adapted UI; no browser-camera API, external web server or Internet permission. A rear YUV420 camera stream is selected near 1280×720. Frames are converted to RGB at the requested long-edge resolution, rotated with the display and passed through an intercepted in-process URL; only new sequence IDs are analyzed. Actual capture/analysis rate and flash behavior on a Samsung S22 Ultra remain to be tested. No calibrated 3D pose or permanent marker identity.
## Build
Java 8 source, Android API 35 android.jar, Android build tools (aapt, d8, zipalign, apksigner), private app-specific signing keystore. Set ANDROID_JAR, BUILD_TOOLS, MARKER_KEYSTORE and MARKER_KEYSTORE_PASSWORD; if javac absent set ECJ_JAR. Run bash android/build.sh. No Gradle or network dependency. Keep signing keystore private and reuse it for install-over updates.
## Guided hardware test
1. Install APK, launch, tap Demo. Confirm 11 dots and one six-dot candidate.
2. Tap Start camera and grant permission. Confirm frames advance; if capture fails export diagnostics.
3. Tap Light on/off during actual preview. Confirm LED physically turns on and off and frames keep advancing. Camera2 reports flash mode/state; this is not physical brightness verification.
4. Flat 5×10 sheet: use flat mode, try 640 and 1280, compare count with actual visibility. For a light background test strict outer ring. Try selected area; rotate phone and reselect if needed.
5. Dome: mode dome, strict ring off; aim at top and three side dots and tune dome span. Candidate grouping is heuristic, not calibrated recognition.
6. Change five sliders live and reset IDs. Optional photo/video test via Android picker. Test Fullscreen; leaving application pauses the native camera and releases torch.
7. Export diagnostics via Android document picker (select Downloads or another destination) and Copy. New diagnostic session retains no prior-session event history; distinct Android version. Logs contain counts, settings, sequence, timings, flash request and capture result, errors, test progress; not image pixels or coordinates. Use Test This Version for guided evidence.
## Developer verification
Signed APK built with API 35, min 26 target 34. Native FramePacketTest verifies padded YUV row/pixel strides, RGBA header, scale and all four rotations. Original web engine synthetic regressions passed, Android bundled engine byte-identical; scripts pass Node syntax. Browser/emulator UI/device test unavailable; compile and signature checks are not physical verification.
