# Marker Tracking Lab — shared intent
Web root v0.1.4 (existing checkpoint) remains independently maintained; Android source and independent candidate baseline under android/. 
F-001: Observe bright 6 mm center / 10 mm OD dark-ring marker with temporary image-space ID, no calibrated metric pose. 
F-002: Detect plausible 3–6 visible-dot dome group; label candidate with visible count, not confirmed dome identity.
F-003: Live tuning bank (brightness, ring contrast, center min/max, dome span), focus region and strict optional visible outer ring.
F-004: Use active camera illumination when supported; native Android backend now Camera2 due to browser torchSupported:false in two field reports. Android flash result still requires physical confirmation.
F-005: Local-only processing, version-specific diagnostics, no camera pixels or marker coordinates in exports; guided tests combine automatic evidence and visual pass/fail.
Version and hardware verification are independent between platforms.

F-006: Distinguish tracking threshold controls from actual camera exposure. v0.1.1 Android adds capability-gated automatic/assisted/manual exposure and torch strength, reports requested and actual capture settings plus near-white proxy, and inline help. Web source remains unchanged; platform capability differences are expected.

F-007: Android v0.1.2 candidate introduces a separate top-anchored dome identity layer, approximate side-slot labels and pose, explicit uncertain labels/phase epochs, flat-like classification and diagnostic counts. Estimated geometry is adjustable; identical domes or extended occlusion cannot guarantee identity. Device test pending. Web root unchanged.

F-008: Android v0.1.3 candidate adds reduced pinhole marker-scale calibration, fixed overhead turntable global marker map with persistent local landmarks and geometric yaw recovery/ambiguity states, 3D map visualization and distance comparison; camera metadata and bounded dual-physical-stream probe. Not calibrated general pose or dense scan; field accuracy pending. Root web unchanged.
