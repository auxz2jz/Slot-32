# Marker Tracking Lab — Slot-32

**Web candidate v0.1.4.** A local-first, mobile-friendly experiment for bright-center, black-ring 3D-scanning reference markers and six-dot hemisphere clusters. No proprietary Creality software or scanner connection is needed.

## Launch
- Use GitHub Pages: Settings → Pages → Deploy from a branch → main, /(root). On successful deployment open https://auxz2jz.github.io/Slot-32/.
- Or serve the root with `python -m http.server 8000` and visit http://localhost:8000 on that computer. A remote phone generally requires HTTPS for camera access.
- Download `index.html` to run the synthetic demo and local photo/video analysis. Camera permissions on local files vary by browser.
- The web app is a single self-contained HTML file without outside libraries or image uploads.

## First test
1. Tap **Demo**: see 5 flat rings and 6 dots on a synthetic dome. The overlay should track 11 temporary IDs; one six-dot cluster should be outlined.
2. Tap **Start camera**, grant permission, aim your phone at several real ring markers in even light and move slowly.
3. Select **Dome targets (3–6 visible)** and aim at the six-dot marker. Adjust Dome span limit if the dots are too far apart or merged with nearby groups.
4. Adjust **Brightness** and **Ring contrast** directly beneath the video; they update as you drag. **Recover bright centers** is on by default and rescues near-white reflective centers surrounded by illuminated gray collars. All five sliders are directly in the live tuning bank (brightness, contrast, minimum/maximum center size and dome span). Open **Target mode, resolution & overlays** for non-slider settings. Fullscreen includes the tuning panel; choose 960/1280 long edge for distant dots.
5. Tap **Test This Version** for guided steps, and **Export diagnostics** to save one JSON report, including persistent event trace and test progress.

## What it measures
Image-space dot centers (bright connected components with ellipticity and sampled dark-ring contrast), temporary motion-predicted IDs, compact three-to-six-dot dome candidate groups, analysis frame rate, processing time, stable IDs and retention. A six-dot candidate is a proximity heuristic, not proof of dome identity. Fully/partially occluded targets, metallic glare, false positives, blur and crossing tracks can affect results. It is not a 3D pose solver, photogrammetry engine or scanner replacement. Reference dimensions from the user-provided product image: 6 mm center, 10 mm outside ring (center/outer ratio 0.60); dome about 35.05 mm wide and 14.99 mm tall. The image does not establish exact marker angles or coordinates. A dome may show only 3–5 of its dots, and a candidate is not a verified dome identity.

Camera frames and media are processed on-device; diagnostic exports exclude pixels, source file names and marker coordinates. The public repository must not receive personal footage or raw diagnostic exports.

Developer checks: `node docs/engine_test.js`; optional full browser smoke: `python docs/smoke_test.py` (Playwright, Pillow and Chromium required). The v0.1.0 field report proved camera access and diagnostic export on a phone (4.27 analysis FPS); hardware performance of v0.1.3 is pending. The 640 setting now means a 640 pixel LONG edge; use 960 or 1280 for small dots. A Light toggle is enabled only if the browser exposes torch capability. v0.1.1 field report negotiation was 30 FPS but delivered mean analysis 4.57 FPS; exact draw/capture timing now logged. v0.1.3 screenshot regression recovered the missed top marker; new physical-camera test pending. See PROJECT_MEMORY.md and docs/TESTING.md.

## Rotation and fresh diagnostics
The landscape layout puts live tuning alongside the preview on short screens. Rotate the phone slowly while tracking a stationary asymmetric group. If the camera frame changes from portrait to landscape, the tracker compares both 90° remaps against actual detected geometry; a supported unambiguous match retains IDs. Ambiguous/insufficient evidence triggers reacquisition with new IDs rather than falsely claiming continuity. In-frame rotations may be recovered even if display orientation is locked. This is still image-space tracking.

Exports now contain current-session events in `events`, with any preceding sessions of the same app version in `previousSessions`; old-version logs are excluded. Tap **New diagnostic session** to clear retained logs for this version before a new controlled test. This does not stop the camera, change settings or reset marker IDs.

## Background clutter and dome mode
- Use **Select target area**, drag a box around the physical sheet or dome with a small margin, and track only inside the box. **Full frame** clears the region. The box is fixed in preview coordinates, not a tracked physical object; keep the targets inside it or reselect. A camera aspect-ratio change clears the box.
- For the user's 5 × 10 sheet, 50 is the expected count when all dots are visible. Do not force/cap the count; use flat mode and optionally **Require visible outer ring** on a light background to reject unbordered white circles. Disable that option for dark surfaces and domes; their outer black edge may be invisible.
- For a dome, select Dome targets, focus around a single dome, and tune Dome span limit if necessary. Grouping uses major-axis size to account for foreshortened side markers; the overlay shows group dot count (e.g. four visible). This remains a heuristic *candidate*, not calibrated 3D identification.
