# SWITZ 4.1 experimental

Patch on top of V4.0 commit adf1101. Extract into the existing repository root. Build via the existing SWITZ Android APK workflow; artifact SWITZ-V4.1-debug.

Canvas: eight quality presets (256,384,512,640,768,896,1024,1280 pixels on long edge). New Manhwa deep ink style, dark-area opacity boost, edge-adaptive stroke radius, and extra high-detail reconstruction passes. Contrast-based detail prioritization is not a semantic eye detector. No claim of exact or human-authored art. Larger presets can be heavy on older phones. PNG export retains rendered canvas, not the original image.

Pro strokes: new local tonal ink mode adds dark-area hatching and Canny contours, exports existing v1 monochrome job. It approximates solid dark areas with lines; it does not transfer native Canvas colors, variable brush pressure or smudge. Original linedraw and SVG import remain available. Original linedraw quality capped at 1024. Pro strokes and Canvas render are separate. App includes a bundled site snapshot; standalone GitHub Pages remains unchanged.

ibisPaint: prepare the blank canvas first, select brush, and verify actual screen bounds. Both Test 10 and Start full drawing show a confirmation then reopen installed ibisPaint X automatically, start after 8 s only if target package is active. Drawing stops if target window ID changes or app leaves foreground. App cannot reliably distinguish the gallery from an actual blank canvas; if gallery or wrong canvas opens, switch away to cancel before drawing. No additional privileges beyond user-enabled accessibility. Turn it off when finished. APK build and actual device testing still required.

## Local validation
JavaScript syntax checks; Chromium DOM-based UI test (not Android WebView): 8 presets, 768px and 1280px painting render, PNG export, 1280px tonal JSON export (9005 paths, 32327 segments), all path coordinates within bounds. Actual APK compilation, automatic ibisPaint launch, and performance on Realme 6 are untested.
