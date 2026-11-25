"""Precompose the audited Phantom V-Log looks for the app's phone SDR input.

This is a display-referred approximation: sRGB decode -> linear BT.709 primaries
-> V-Gamut -> V-Log -> original LUT. It cannot recover phone tone mapping or HDR.
Panasonic formula and matrix: VARICAM V-Log/V-Gamut Reference Manual, pp. 4-5.
sRGB transfer function: W3C CSS Color 4, sample color-conversion code.
Original preset keys, hashes and packed tables are retained unchanged.
"""
from pathlib import Path
import argparse
import hashlib
import json
import struct

import numpy as np


VGAMUT_TO_709 = np.array([
    [1.806576, -0.695697, -0.110879],
    [-0.170090, 1.305955, -0.135865],
    [-0.025206, -0.154468, 1.179674],
], dtype=np.float64)
RGB709_TO_VGAMUT = np.linalg.inv(VGAMUT_TO_709)


def phone_to_vlog(rgb):
    rgb = np.clip(np.asarray(rgb, dtype=np.float64), 0.0, 1.0)
    linear = np.where(rgb <= .04045, rgb / 12.92, ((rgb + .055) / 1.055) ** 2.4)
    gamut = np.maximum(linear @ RGB709_TO_VGAMUT.T, 0.0)
    return np.clip(np.where(gamut < .01, 5.6 * gamut + .125,
                            .241514 * np.log10(gamut + .00873) + .598206), 0.0, 1.0)


def sample(table, rgb):
    edge = table.shape[0]
    position = np.clip(rgb, 0, 1) * (edge - 1)
    low = np.floor(position).astype(np.int32)
    high = np.minimum(low + 1, edge - 1)
    fraction = position - low
    result = np.zeros_like(position)
    for corner in range(8):
        indices = np.where([(corner & (1 << axis)) != 0 for axis in range(3)], high, low)
        weights = np.prod(np.where([(corner & (1 << axis)) != 0 for axis in range(3)], fraction, 1 - fraction), axis=1)
        result += table[indices[:, 2], indices[:, 1], indices[:, 0]] * weights[:, None]
    return result


def adapted_table(original, edge=65):
    source_edge = struct.unpack('>i', original[:4])[0]
    assert len(original) == 4 + source_edge ** 3 * 3
    table = np.frombuffer(original, dtype=np.uint8, offset=4).reshape(source_edge, source_edge, source_edge, 3) / 255.0
    b, g, r = np.indices((edge, edge, edge), dtype=np.float64)
    rgb = np.stack((r.ravel(), g.ravel(), b.ravel()), axis=1) / (edge - 1)
    output = np.empty_like(rgb)
    for start in range(0, len(rgb), 32768):
        output[start:start + 32768] = sample(table, phone_to_vlog(rgb[start:start + 32768]))
    assert np.isfinite(output).all()
    packed = np.floor(np.clip(output, 0, 1) * 255 + .5).astype(np.uint8).tobytes()
    return struct.pack('>i', edge) + packed


def adapt_collection(directory):
    directory = Path(directory)
    path = directory / 'looks.json'
    presets = json.loads(path.read_text(encoding='utf-8'))
    output = directory / 'phone-luts'
    output.mkdir(exist_ok=True)
    adapted = []
    for preset in presets:
        phantom = any(p.startswith('Vlog/阿莱ARRI vlog/') for p in preset.get('sourcePaths', []))
        if not phantom or preset['category'] == '技术转换':
            continue
        original = (directory / preset['asset'].removeprefix('duo/')).read_bytes()
        assert hashlib.sha256(original).hexdigest() == preset['packedSha256']
        packed = adapted_table(original)
        name = preset['id'] + '.clut'
        (output / name).write_bytes(packed)
        preset.setdefault('sourceInput', preset['input'])
        preset['input'] = '手机 SDR 近似适配 · Phantom V-Log 风格'
        preset['needsAdapter'] = False
        preset['phoneAsset'] = 'duo/phone-luts/' + name
        preset['phoneAssetSha256'] = hashlib.sha256(packed).hexdigest()
        preset['phoneAdaptation'] = 'srgb-to-vgamut-vlog-v1'
        adapted.append(preset['id'])
    assert len(adapted) == 10, 'Expected the ten audited Phantom creative looks'
    path.write_text(json.dumps(presets, ensure_ascii=False, indent=2), encoding='utf-8')
    return adapted


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--directory', type=Path, default=Path(__file__).resolve().parents[1] / 'app/src/main/assets/duo')
    args = parser.parse_args()
    result = adapt_collection(args.directory)
    print(json.dumps(dict(adapted=len(result), edge=65, preserved_originals=True)))
