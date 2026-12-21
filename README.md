# SWZ Auto Draw V1.0

Static, browser-local image-to-stroke converter plus a Python/ADB runner for ibisPaint X. No private IP, local web server, backend, API key, or image upload is required. ADB must already be connected on the Android device. Only use it on your own blank drawing canvas.

## Host
Create a separate GitHub repository (e.g. `swz-auto-draw`), upload the contents of this folder to its root, then Settings → Pages → Deploy from a branch → main → /(root) → Save. Alternatively deploy the folder as static files to Cloudflare Pages.

## Use
1. Open hosted site; select PNG/JPG; choose mode, detail, sensitivity; Generate. Compare preview, then export Drawing job (.json) and download runner.py.
2. On Termux: `pkg install python android-tools -y`, `termux-setup-storage`, `adb devices`. Keep ADB authorized on your own device.
3. Open ibisPaint X in portrait. Create blank canvas, black hard brush, low stabilizer. Find the visible canvas rectangle in screen pixels (not the 2048×2048 document size). Android Developer options Pointer location can help; turn it off after calibration. Keep away from toolbars.
4. Dry run: `python ~/storage/downloads/runner.py ~/storage/downloads/SWZ_Drawing.json --device emulator-5554` (use the device ID actually shown by adb devices). Enter LEFT TOP RIGHT BOTTOM from step 3.
5. First test: repeat with `--run --limit 10`. Type DRAW and switch to the blank ibisPaint canvas in 10 seconds. If correct, undo test strokes and repeat with `--run` and no limit. The runner checks foreground before each swipe. Switch away from the app to stop (one in-flight swipe may finish), or Ctrl+C in Termux. Do not zoom or move the canvas mid-run.

## Limits
This is monochrome stroke approximation, not exact pixel reproduction. Ink mode thins dark regions into centerlines; Photo outlines uses Sobel edges; Ink + hatching adds dark horizontal strokes. Solid fills, colors and pressure are not replicated. The runner draws straight segments using standard ADB input swipe; curves become separate swipes and dense images can take a long time. Screen bounds are manually calibrated. Portrait only. Actual performance and ibisPaint foreground identification must be checked on the device. No automatic permissions, root, or network listener. Disable debugging when finished.
