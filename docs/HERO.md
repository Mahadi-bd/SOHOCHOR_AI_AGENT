# Home hologram

* The top of the home screen plays `app/src/main/assets/hero/loop.mp4` (the 10 second, 1280x720, silent LIFE EASY / Sahachor hologram loop supplied by the owner) with Media3 ExoPlayer on a TextureView. The clip is listed twice in the playlist so the player moves to the second copy without a pause; `poster.jpg` shows until the first frame is drawn.
* It plays only while the hero is open and the app is in front (`LoopVideo(active = ...)`), and the player is released when the part leaves the screen, so switching tabs is safe and nothing runs in the background.
* The hero is 16:9 at the full width of the phone. It closes while typing or waiting for an answer and opens with the ▾ button; three chips show tasks, updates and cash and open those pages.
* Character choice (Settings, Home character): LIFE EASY hologram (video), My photo hologram, or Off. The photo version (`HoloPortrait`) shows the user's own photo in cyan with turning rings and a scan line, drawn by Compose. `FaceCrop` finds the face with Android's `FaceDetector` (no network) and saves a square picture in the app's files.
* An earlier live 3D version (Filament + a .glb) was removed: it crashed when the chat page was left and added about 20 MB to the app.
