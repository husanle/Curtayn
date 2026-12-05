# CUBE 0.3.10-cube.13

Ports the shared camera, streaming JPEG/YUV export, front-camera orientation, film grain,
engraved ISO/EV scale and larger fixed body-index changes from Duo's `e291093` checkpoint.
The original CUBE-only film workflow, local import/input adapters, delete/favourite/sorting
features and manual/automatic advance logic remain. No Master or instant-camera UI is added.

Native and probability-lookup rendering tests cover the export path; actual OEM sensor MP
availability remains a hardware/API access limit. This release reports the largest exposed
size and does not claim all advertised sensor modes are available.
