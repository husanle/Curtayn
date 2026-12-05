# Sound and camera metadata update

The sound preference now gates the actual player, including audition actions and delayed
shutter callbacks. Muting invalidates queued requests and immediately stops active tracks;
turning sound back on does not replay old requests. Saved configurations restore this same
player state. Generic Android/Compose click sounds are disabled so that only the app's
selected sound effects play. Haptic strength remains an independent preference.

The Android `mustPlayShutterSound()` requirement is retained. When it is reported by the
device, the settings screen explicitly identifies the system shutter requirement while
custom sounds are muted. The app does not change global media or system volumes.

The camera catalogue retains already advertised RGB modules when physical size/FOV
metadata is missing, using opaque identifiers and generic lens names where necessary.
It first uses each sensor's own geometry/calibration, then a meaningful CameraX intrinsic
zoom ratio. For Xiaomi 13 Ultra (`ishtar`, `2304FPN6DC/G`), measured optical focal length
and aperture can recover missing 12/75/120 mm module labels. These official module values
are from https://www.mi.com/global/product/xiaomi-13-ultra/specs/ .

This never generates camera IDs or labels digital crops as extra optical cameras. It
does not unlock lenses hidden by a vendor's access policy. Other phones' valid metadata
is retained. Unknown FOV is omitted from equivalent-focal EXIF instead of fabricated.
Actual Xiaomi 13 Ultra availability still requires verification on that device.
