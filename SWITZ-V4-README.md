# SWITZ V4 — Painting Studio (experimental)

Apply this patch to the existing `swz-auto-drawing` checkout at V3.1 (the Android module, Geometry.java, DrawService.java and original service XML remain in that repository). It does not replace the hosted website at the repo root. The Android app includes a bundled snapshot of Classic V1.1 / Pro V2, an on-device HTML Canvas painter and the V3 continuous-stroke compatibility activity. Hosted website updates do not automatically update the bundled snapshot. The Pro linedraw worker still downloads the pinned runtime and engine over HTTPS; native Canvas and Classic work without a network after installation. No private server or Termux at drawing time.

## Install source patch and build

```sh
cd ~/swz-auto-drawing
unzip -o /sdcard/.android/srt/bot/SWITZ_V4_Studio_Patch.zip && git add . && git commit -m "SWITZ V4 Painting Studio" && git push origin main
```

Open Actions → SWITZ Android APK → Run workflow on main. Download `SWITZ-V4-debug` artifact from a successful run. Unzip it and install `app-debug.apk`. Android app id remains `studio.swz.draw`, versionCode 4. Debug signing on different hosted runners may differ; if the system reports a signing conflict, save any needed local files/settings before uninstalling the earlier debug build. Only install the artifact from your own build and restore unknown-app installation settings after install.

## Canvas Studio
- Import a source image (PNG/JPG/WebP). Choose Auto detect or Painterly / Ink / Charcoal / Soft portrait. Auto uses colour spread and tonal distribution, not semantic recognition.
- Source match samples local image colours; Soft reduces chroma; Reduced palette quantizes; Monochrome and Charcoal use luminance. Brightness and contrast are adjustable. Palette preview comes from the transformed image.
- Fast (384px), Studio (640px), Fine (896px) set maximum dimension. Generate creates coarse-to-fine brush passes. Structure-tensor local gradient estimates tangent direction, color changes constrain stroke growth, source luminance and tapered endpoints vary width and opacity. Soft radial brush dabs use alpha compositing; pigment carry mixes sampled underlying colour for a directional smudge-like effect. This is an approximate procedural effect, not a physics simulation or real stylus pressure. Stop preserves a partial result; Save PNG exports the generated bitmap through Android's document picker. A reference/painting toggle compares the two. No reference pixels are directly pasted into the generated result; the source is sampled for color and stroke planning.
- Source and output are held in memory for the current session. Save before switching away or exiting. Persistent editable layers/project history are not included.

## ibisPaint compatibility
- Use Pro strokes or Classic in the built-in website. Import an unfilled monochrome SVG or generate linework. Select **Send to ibisPaint**: the local job is transferred to the native compatibility activity. It validates the job; drawing starts only after a separate user confirmation and explicit accessibility permission.
- Calibrate bounds on a blank ibisPaint X canvas, choose a brush, test 10 strokes. Use only your own drawing canvas. Stop by switching away; an in-flight stroke may finish. Disable accessibility after the session.
- Colour, pressure, smudge and blending are rendered inside Canvas Studio only. External app mode remains monochrome continuous paths; it cannot set ibisPaint's exact brush pressure, colour or shading automatically. Export PNG and import as a normal image layer in ibisPaint if needed; it is not an ibisPaint stroke replay.

## Verification
- Desktop Chromium component test with the bundled HTML/CSS/JS inlined: generated and saved actual charcoal painting, toggled reference, verified Classic conversion and imported the existing 450-path SVG via Pro. JS syntax and XML parse checks passed. Android SDK is not installed in the authoring environment; APK compilation, actual WebView file picker/bridge, pinned online Linedraw runtime, mobile memory/latency, and accessibility drawing still need GitHub Actions and device tests. No guaranteed exact image replication.
