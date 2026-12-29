# Home hologram

* Model: `app/src/main/assets/models/hologram.glb` is `lifeeasy-sahachor-hologram-uncompressed.glb` with the three `KHR_animation_pointer` channels removed (the matrix-code scroll and the nameplate flicker; the model has fallback motions for them) so Filament's glTF loader reads it without surprises. No Draco, so no decoder is needed.
* The character sits at the origin; the camera is an orbit camera around (0, 0.1, 0) at distance 3.7. The scene turns about 14 degrees a second when nobody touches it and plays its own 10 second loop (`IdleHologramLoop`).
* Light: one directional light (from ModelViewer) and a plain ambient light; no environment maps, so the APK stays small. Drawing is limited to about 30 frames a second and stops when the hero is closed or the app is not in front.
* Character photo: `FaceCrop` finds the face with Android's `FaceDetector` (no network), cuts a square, saves `character_face.jpg` in the app files; `FaceTexture.build` projects it onto the front of the head sphere's 1024x512 map in a cyan hologram tint; the material called `Face` gets it as `baseColorMap` and `emissiveMap`. Changing or removing the photo rebuilds the scene.
* If the scene cannot start (no GPU surface, out of memory) or the phone reports low RAM, `HoloPortrait` is shown instead: rings, a scan line and the photo, drawn by Compose.
* Settings: Home character: Live 3D / Light / Off, auto turn, choose photo, back to the original.
