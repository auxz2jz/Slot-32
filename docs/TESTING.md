# Diagnostic coverage / guided testing
Candidate v0.1.0. All controls use a bounded local JSON event trace (session/correlation IDs and UTC/monotonic times). Export includes recent trace, settings, metrics, sanitized errors and guided test results. Local storage can be unavailable; export notes persistence status. No frames, image paths/names, or dot coordinates are logged. Diagnostic counts are not ground truth; user must visually verify.
| Workflow | Evidence / pass | Failure / events |
|---|---|---|
| Start camera / stop / switch | Permission and actual first processed frame, tracks stopped with source cleared | CAMERA_FAILED, CAMERA_ENDED, FRAME_STALL; SOURCE_START, SOURCE_ACTIVE, FIRST_FRAME_PROCESSED, SOURCE_STOPPED |
| Demo | 11 detected, 11 stable, one complete cluster over multiple frames | TRACKING_SAMPLE; detection/rejection counts; visual failure |
| Open photo/video | decoded dimensions and actual first processed frame; video frames advance | FILE_FAILED; UNSUPPORTED_FILE |
| Detector, tracking, grouping | actual accepted/rejected counts and stable IDs, retention, visually correct overlay; single photo must not report stable tracks | ANALYSIS_FAILED; TRACKING_SAMPLE; FRAME_STALL |
| Mode, resolution, thresholds, spacing, IDs/trails and defaults | changed values and actual next frame; visually check behavior | SETTING_CHANGED, ANALYSIS_DIMENSIONS, SETTINGS_RESET |
| Reset IDs | tracker reset and next frame with fresh IDs | IDS_RESET |
| Fullscreen | fullscreen state change | FULLSCREEN_CHANGED / FULLSCREEN_FAILED |
| Guided test | objective evidence gate and human visual confirmation, persistent progress | STEP_PASSED, STEP_FAILED, TEST_INTERRUPTED |
| Diagnostic export/copy | generated nonempty report, browser download request, clipboard promise result; user verifies file | REPORT_GENERATED, DOWNLOAD_REQUESTED, COPY_COMPLETED, COPY_FAILED, EXPORT_FAILED |
User tests: Demo → camera → flat markers → dome → settings/reset → export. Use Expected behavior failed if visual results are wrong and export the report. Export again after ending the guided test to include final result. A standard phone camera may not illuminate reflective dots like a scanning system.
