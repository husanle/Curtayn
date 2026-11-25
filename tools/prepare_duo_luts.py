"""Compile the audited personal CUBE collection to the app's SDR RGB8 format.

Requires NumPy. Original files are read only; hashes are checked against the audit.
The 13 Duo.1 identifiers remain stable so an update keeps existing selections.
"""
from pathlib import Path
import argparse
from collections import Counter
import hashlib
import json
import re
import struct

import numpy as np
from adapt_phantom_luts import adapt_collection


LEGACY = [
    ('gr3-negative', '负片', 'RICOH', 'SD', 'GR3', '理光GR逆向/GRlll负片/Ricoh_GR3_Negative_33_Rec709.cube'),
    ('gr3-positive', '正片', 'RICOH', 'SD', 'GR3', '理光GR逆向/GRlll负片/Ricoh_GR3_POSI_33_Rec709.cube'),
    ('gr3-hibw', '高对比黑白', 'RICOH', 'SD', 'GR3', '理光GR逆向/GRlll负片/Ricoh_GR3_HiBW_33_Rec709.cube'),
    ('m9-standard', '标准', 'Leica', 'SD', 'M9', 'LeicaM9CCD逆向/V3/LEICA_M9_STD_V3.cube'),
    ('m9-vivid', '鲜艳', 'Leica', 'SD', 'M9', 'LeicaM9CCD逆向/V3/LEICA_M9_VIVID_V3.cube'),
    ('m9-bw', '黑白', 'Leica', 'SD', 'M9', 'LeicaM9CCD逆向/V3/LEICA_M9_BW.cube'),
    ('canon-standard', '标准', 'Canon', 'SD', 'EOS5D2', '佳能5D2逆向建议浓度70%/Canon  5D Mark II STD.cube'),
    ('canon-portrait', '人像色彩', 'Canon', 'SD', 'EOS5D2', '佳能5D2逆向建议浓度70%/Canon 5D Mark II PORT.cube'),
    ('fuji-cc', 'Classic Chrome', 'Fujifilm', 'SD', 'X100VI', '英泽君/富士机内/CLASSIC CHROME-CC-JPG.cube'),
    ('fuji-nc', 'Classic Negative', 'Fujifilm', 'SD', 'X100VI', '英泽君/富士机内/Classic Neg -NC- JPG.cube'),
    ('fuji-acros', 'ACROS', 'Fujifilm', 'SD', 'X100VI', '英泽君/富士机内/ACROS - JPG.cube'),
    ('instax-local', 'Instax', 'Fujifilm', 'INSTANT', '', '富士拍立得/Instax v1.cube'),
    ('polaroid-local', 'Polaroid', 'Polaroid', 'INSTANT', '', '宝丽莱/Polaroid.cube'),
]


DEFAULTS = {'GR3': '理光GR逆向/GRlll负片/Ricoh_GR3_Negative_33_Rec709.cube', 'M9': 'LeicaM9CCD逆向/V3/LEICA_M9_STD_V3.cube', 'EOS5D2': '佳能5D2逆向建议浓度70%/Canon  5D Mark II STD.cube', 'X100VI': '英泽君/富士机内/CLASSIC CHROME-CC-JPG.cube', 'GR2': '理光GR逆向/GR II/Ricoh_GR2_POSI_33_Rec709 V2.cube', 'GR4': '理光GR逆向/GR4黄绿/Ricoh_GR4_CinemaGreen_33_Rec709.cube', 'GRD': 'GLOAM预设/标准版/GRD/POSITIVE.cube', 'G12': 'GLOAM预设/标准版/G12/NATURAL.cube', 'M240': '徕卡M240逆向/M240 Std.cube', 'RD1': '爱普生逆向/EPSON_RD1_STD_sRGB.cube', 'CONTAX_N': '康泰时N逆向/CONTAX N DIGITAL Standard.cube', 'HASSELBLAD': 'Hasselblad 哈苏 逆向/Hasselblad_HNCS.cube'}

def medium_for(record):
    category, name = record['category'], record['name']
    if category in ('数码机身', '机内色彩'):
        return 'SD'
    if '即显' in category or re.search(r'instax|polaroid|fp[-_ ]?(100|3000)', name, re.I):
        return 'INSTANT'
    if category in ('胶片风格', '电影风格') or re.search(
            r'portra(?:[_ -]?\d|\b)|pt(160|400|800)|kodak|superia|ektar|gold.?200|52(03|07|19)', name, re.I):
        return 'FILM'
    return 'SD'


def camera_for(record):
    name = record['path'] + ' ' + record['brand']
    for pattern, camera in (
        (r'gr.?3|gr.?iii', 'GR3'), (r'gr[-_ ]?(?:2|ii)(?:\b|_)', 'GR2'),
        (r'gr[-_ ]?(?:4|iv)(?:\b|_)', 'GR4'), (r'grd(?:\b|_)|gr.?digital', 'GRD'),
        (r'g12', 'G12'), (r'm240', 'M240'), (r'r[-_ ]?d[-_ ]?1', 'RD1'),
        (r'contax|康泰时', 'CONTAX_N'), (r'hasselblad|哈苏', 'HASSELBLAD'),
        (r'm9', 'M9'), (r'5d', 'EOS5D2'),
        (r'fuji|富士|\bFX /|acros|classic.?ch|classic.?neg|nostalgic|provia|velvia|eterna', 'X100VI'),
    ):
        if re.search(pattern, name + ' ' + record['family'], re.I):
            return camera
    return ''


def display_metadata(record):
    """User-confirmed product identity; retain the original source path and hash."""
    if re.search(r'\b(?:PR400L|Pro400L)\b', record['name'], re.I):
        return (re.sub(r'\bPR400L\b', 'Pro400L', record['name'], flags=re.I),
                'Fujifilm', re.sub(r'\bPR400L\b', 'Pro400L', record['family'], flags=re.I))
    return record['name'], record['brand'], record['family']


def needs_adapter(record, text):
    declared = ' '.join(re.findall(
        r'^\s*#\s*INPUT[_ ]?(?:GAMMA|PROFILE|COLORSPACE|COLOURSPACE)(?:\s*[:=]\s*|\s+)([^\r\n]+)$',
        text, re.I | re.M))
    tags = re.findall(r'#\s*LUMIXPHOTOSTYLE\s+([^\s#]+)', text, re.I)
    return bool(
        record['category'] == '技术转换'
        or re.search(r'log|aces.?cc|linear|hlg|st.?2084|\bpq\b', declared, re.I)
        or any(re.search(r'log|aces.?cc|linear|hlg|st.?2084|\bpq\b', tag, re.I) for tag in tags)
        or re.search(r'v[-_ ]?log|f[-_ ]?log|s[-_ ]?log|n[-_ ]?log|d[-_ ]?log|canon[-_ ]?log|logc', record['path'], re.I)
        or re.search(r'V-Log', record['input_basis'], re.I)
    )


def packed_cube(text):
    edge = int(re.search(r'^\s*LUT_3D_SIZE\s+(\d+)', text, re.M).group(1))
    assert 2 <= edge <= 65
    rows = []
    for line in text.splitlines():
        fields = line.split('#', 1)[0].strip().split()
        if not fields:
            continue
        if fields[0] in ('DOMAIN_MIN', 'DOMAIN_MAX'):
            expected = 0.0 if fields[0] == 'DOMAIN_MIN' else 1.0
            assert len(fields) == 4 and all(float(x) == expected for x in fields[1:])
        elif fields[0] not in ('TITLE', 'LUT_3D_SIZE'):
            assert len(fields) == 3
            rows.extend(float(x) for x in fields)
    values = np.asarray(rows, dtype=np.float32)
    assert values.size == edge ** 3 * 3 and np.isfinite(values).all()
    # Match Cube.parse's Float clamp, multiplication and roundToInt, including ties.
    rgb = np.floor(np.clip(values, 0, 1) * np.float32(255) + np.float32(.5)).astype(np.uint8).tobytes()
    return edge, struct.pack('>i', edge) + rgb


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--source', type=Path, required=True)
    parser.add_argument('--inventory', type=Path, required=True)
    parser.add_argument('--output', type=Path, default=Path(__file__).resolve().parents[1] / 'app/src/main/assets/duo')
    args = parser.parse_args()
    records = json.loads(args.inventory.read_text(encoding='utf-8'))['records']
    by_path = {r['path']: r for r in records}
    aliases = {}
    for record in records:
        aliases.setdefault(record['sha256'], []).append(record['path'])
    legacy_by_path = {row[-1]: row for row in LEGACY}
    ordered = [by_path[row[-1]] for row in LEGACY] + records
    output, seen = [], set()
    (args.output / 'luts').mkdir(parents=True, exist_ok=True)
    for record in ordered:
        sha, relative = record['sha256'], record['path']
        if sha in seen:
            continue
        raw = (args.source / relative).read_bytes()
        assert hashlib.sha256(raw).hexdigest() == sha, f'Source changed since audit: {relative}'
        text = raw.decode('utf-8-sig')
        edge, packed = packed_cube(text)
        medium = medium_for(record)
        camera = camera_for(record) if medium == 'SD' else ''
        key = 'bundle-' + sha
        label, brand, group = display_metadata(record)
        if relative in legacy_by_path:
            old_key, label, brand, medium, camera, _ = legacy_by_path[relative]
            key = 'duo-' + old_key
            filename = old_key + '.clut'
        else:
            filename = key + '.clut'
        blocked = needs_adapter(record, text)
        basis = record['input_basis']
        input_note = basis + (' · 需要输入适配' if blocked else ' · 本地风格试用')
        (args.output / 'luts' / filename).write_bytes(packed)
        output.append(dict(
            id=key, label=label, brand=brand, medium=medium, camera=camera,
            cameras=sorted({camera_for(by_path[p]) for p in aliases[sha] if medium_for(by_path[p]) == 'SD'} - {''}) if medium == 'SD' else [],
            input=input_note, needsAdapter=blocked, group=group,
            defaultFor=[model for model, path in DEFAULTS.items() if path in aliases[sha]],
            asset='duo/luts/' + filename, hash=sha, edge=edge,
            packedSha256=hashlib.sha256(packed).hexdigest(),
            mono=bool(re.search(r'\b(?:bw|hibw|acros)\b|黑白', label, re.I)),
            credit='用户提供的本地 LUT · ' + relative + '；风格参考不等于真实机型色彩认证',
            category=record['category'], variant=record['variant'], curator=relative.split('/')[0], sourcePaths=aliases[sha],
        ))
        seen.add(sha)
    assert len(output) == len(aliases)
    assert sum(len(p['defaultFor']) for p in output) == len(DEFAULTS)
    assert all(not p['needsAdapter'] for p in output if p['defaultFor'])
    (args.output / 'looks.json').write_text(json.dumps(output, ensure_ascii=False, indent=2), encoding='utf-8')
    known = {r['sha256']: dict(category=r['category'], brand=display_metadata(r)[1], group=display_metadata(r)[2], input=r['input_basis']) for r in records}
    (args.output / 'recognized-luts.json').write_text(json.dumps(known, ensure_ascii=False), encoding='utf-8')
    adapt_collection(args.output)
    output = json.loads((args.output / 'looks.json').read_text(encoding='utf-8'))
    print(json.dumps(dict(
        presets=len(output), source_files=len(records), exact_duplicates_removed=len(records) - len(output),
        binary_bytes=sum((args.output / p['asset'].removeprefix('duo/')).stat().st_size for p in output),
        needs_adapter=sum(p['needsAdapter'] for p in output), media=dict(Counter(p['medium'] for p in output)),
        dimensions=dict(Counter(p['edge'] for p in output)),
    ), ensure_ascii=True))


if __name__ == '__main__':
    main()
