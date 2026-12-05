# Shared rendering and camera work

This checkpoint is implementation work, not a released APK or a claim that every phone
model has been physically tested. The all-model manufacturer catalogue and OEM SDK
access investigation are still in progress.

- Scanline libjpeg-turbo encoding bounds uncompressed memory for large photos.
- The export renderer preserves EXIF transformations, film edges, instant paper and stamps.
- Camera2 can request maximum sensor pixel mode and full-size YUV when advertised by
  the operating system. It does not invent hidden camera IDs or undocumented vendor tags.
- Physical-module captures validate focal metadata and do not silently substitute the main
  camera. Failed maximum-size requests return an explicit error and recover preview.
- Front preview is mirrored; saved-photo EXIF and reflection are normalised once.
- Grain now uses Poisson dye-site counts, jittered sites and optical filtering rather than
  a repeating bitmap or smooth interpolated noise. ISO strength remains adjustable in film.
- Film ISO uses a real scale that stays at the selected stop. Digital has no extra simulated
  ISO scale. Exposure engravings rotate together; the larger chamfered body index is fixed.

Validation: JVM/Robolectric tests and Android Lint pass. Six native photo tests pass on
OnePlus 13 (PJZ110, API 36, GLES 3.2): a synthetic 200 MP JPEG, eight orientation/mirror
combinations, increasing ISO variation without a mean-tone shift, existing frame placement,
photographic samples, and YUV plane/range handling. No surroundings were photographed.

The phone's read-only camera report exposes rear JPEG/YUV maxima of 4096x3072 and
front 3280x2464, with no maximum-resolution sensor maps. The manufacturer's nominal
50 MP / 32 MP specifications cannot be promised through these public API results.
Developer access approval and corresponding OEM capabilities are separate requirements.

Generated dial faces use the built-in ImageGen tool. Final prompts and original generated
paths are recorded in tools/exposure-controls-generation-v4.json. V3 deep-dish faces were
rejected and are not packaged. Barlow Semi Condensed is included under SIL OFL; libjpeg-turbo
licences are available in the app's credits.
