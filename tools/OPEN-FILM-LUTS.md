# Reproduce the open cinema LUTs

Source: https://github.com/JanLohse/spectral_film_lut
Revision: 6b3d4e1f5c86707ee5b2bfaeec0f95a0506bd21b (MIT).

Clone that revision into `research/open-luts/spectral_film_lut`, then run `tools/generate_open_films.py` with the upstream dependencies installed. The export uses the reviewed core directly; no GUI is required. Versions used for the shipped export: colour-science 0.4.7, numpy 2.5.5, scipy 1.18.1, numba 0.68.1, matplotlib 3.11.2, networkx 3.7.

Recipe: Kodak 5207 or 5219 negative to Kodak 2383 print; 33x33x33; full pipeline; sRGB input; Rec.709 primaries with sRGB output transfer; exposure illuminant 6500 K; Simple Matrix upsampling. Finite output is clipped to [0,1] and exported in Adobe CUBE red-fastest order. The generated manifest contains the source revision, hashes and neutral sample values. The assets bundle includes that manifest and the complete upstream MIT license.

M72 is the user's existing PennL1/GLOAM file. It is not part of this open-source generation recipe and is not described as an open-source GitHub LUT.
