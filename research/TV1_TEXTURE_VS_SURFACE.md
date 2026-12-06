# TV1: TextureView versus SurfaceView for Kestrel's own player

Owner, 2026-12-04, verbatim: "I discovered that textureview is significantly sharper for videos than surfaceview on my tablet. Should anything be changed in kestrel to default to textureview?"

## What is measured, what is guessed

- MEASURED by the owner (by eye, on this tablet, probably in YT Lite's "Compatible video picture" switch): a TextureView film is clearly sharper than a SurfaceView film. Not measured by me, no numbers.
- MEASURED earlier, same tablet (research/YTLITE_SAME_TABLET_2026-12-03.md section 2): the same 720p60 film on a TextureView made the GPU redraw the whole window for every frame: 1771 window frames against 105, 595 of them over 33 ms against 19, 97 % of the frames late; the Mali-G52 MC2 manages about 30 full-window frames a second. That test had NO row for a 24, 25 or 30 fps film.
- GUESS (not checked): why it is sharper. A SurfaceView is its own layer, scaled to the picture box by the display hardware (HWC) on this MediaTek chip, whose scaler may be a poor one when it takes a 1280x720 film down to about 600 px wide; a TextureView is drawn by the GPU with filtering. If that is the cause, a smaller source (480p) on a SurfaceView would also look different, which nobody has tried.

## Where Kestrel draws video

| Where | View | Changed by TV1 |
| :- | :- | :- |
| Full-screen own player (`NativePlayerActivity`, Media3) | SurfaceView | yes, through `PictureSurface` |
| In-page own player (`InlinePlayer`, Media3, media-overlay SurfaceView above the engine's surface) | SurfaceView | yes, through `PictureSurface` (overlay flag kept) |
| A page's own video in the engine (YouTube in a page, any player Kestrel does not take over) | the engine's compositor, inside the GeckoView surface | NO: the only lever is `BACKEND_TEXTURE_VIEW` for the WHOLE page, which composites every pixel of every page twice. Not done, still banned by the guard |

## The change (alpha129)

- core `VideoPicture`: Automatic = TextureView only for a film whose frame rate is known and at most 30.5 fps; 50 and 60 fps and "frame rate unknown" stay on the SurfaceView that has always worked. "Always sharper" and "Always smoother" override it.
- `PictureSurface` (geckoapp web): a film starts on a SurfaceView, and is swapped ONCE for a TextureView when the player knows the frame rate (`videoFormat.frameRate`, from the size and track callbacks), in the same place with the same layout; swapped back if a quality change brings a film above 30 fps. One log line per swap: `inline|player picture: sharp (TextureView) at 24.0 fps`.
- Settings > Video & page animation > "Picture of Kestrel's own player" (Automatic default, 0/1/2 in `vid_picture`, in the backup). Takes effect for the next film.
- `OwnerRulesTest.yl1d...` now allows the word TextureView in ONE file (PictureSurface) and still bans `BACKEND_TEXTURE_VIEW` everywhere and async MediaCodec queueing.

## NOT proven (say this wherever it is quoted)

- That Automatic looks sharper on the tablet, or that a 24/25/30 fps film on a TextureView is smooth there (the 30 fps edge is right at the GPU's measured limit; if 30 fps films stutter the cap goes to 25.5).
- That the swap shows no black flash or wrong size on the tablet or in the inline box (only the Kotlin compiles and the unit tests ran; no emulator here).
- That the in-page TextureView stays above the engine's surface and under the controls (reasoned from Android's layer order: a window view is drawn above a SurfaceView's layer; not seen).

## What the owner can do in a minute

Settings > Video > "Picture of Kestrel's own player": try "Always sharper" and "Always smoother" on a 24/30 fps film and on a 60 fps film, then Send now in Live diagnostics; the `picture:` lines say which view each film used and at which frame rate, and the digest's frame lines show whether it was late.
