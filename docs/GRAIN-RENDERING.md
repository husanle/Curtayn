# Film grain

Curtayn uses a real-time approximation, not a measured reproduction of a named emulsion.
The selected CUBE remains responsible for colour. ISO changes site scale and fluctuation
strength; the separate amount control changes strength only. Digital mode has no simulated ISO setting.

The renderer samples Poisson-distributed dye-site counts at independently jittered positions,
filters their contribution with an optical Gaussian footprint, and combines a small coarse
population with fine sites. Site rate follows local tone. Colour layers have restrained
independent variation; monochrome shares one layer. The bounded scan response includes a
second-order mean correction. A per-shot seed and image-wide coordinates keep preview,
tiles and retries stable. The probability lookup table is not a repeating grain texture.

References consulted:

- [Grainlegit](https://github.com/mir/grainlegit), MIT, Marat Yuldashev, 2026:
  exposure-dependent Poisson dye populations and optical filtering. Curtayn's GLES 3.0
  approximation is written independently; it does not embed the Rust/Vulkan application.
- [Newson et al., Realistic Film Grain Rendering, IPOL 2017](https://doi.org/10.5201/ipol.2017.192):
  stochastic microscopic grain formation. The GPL implementation is not included.

Grey charts check tone drift, increasing ISO strength and tile continuity. Photographic
examples are also required to assess appearance; numeric variance alone cannot establish realism.
