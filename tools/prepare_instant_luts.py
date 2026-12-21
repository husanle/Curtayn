from pathlib import Path
import json,hashlib,sys
sys.path.insert(0,str(Path('tools').resolve()))
from prepare_duo_luts import packed_cube
root=Path('app/src/main/assets/duo/instant-open');(root/'luts').mkdir(exist_ok=True)
pin='af957b631a304e6be94778b96cb3395de3438e9f'
# ID, display name, brand, upstream path, paper family, variant
items = [
    ('px70', 'PX-70', 'Polaroid', 'instant_consumer/polaroid_px-70', 'PX-70', '原版'),
    ('px70-warm', 'PX-70 Warm', 'Polaroid', 'instant_consumer/polaroid_px-70_warm', 'PX-70', '暖调'),
    ('px70-cold', 'PX-70 Cold', 'Polaroid', 'instant_consumer/polaroid_px-70_cold', 'PX-70', '冷调'),
    ('px680', 'PX-680', 'Polaroid', 'instant_consumer/polaroid_px-680', 'PX-680', '原版'),
    ('px680-warm', 'PX-680 Warm', 'Polaroid', 'instant_consumer/polaroid_px-680_warm', 'PX-680', '暖调'),
    ('px680-cold', 'PX-680 Cold', 'Polaroid', 'instant_consumer/polaroid_px-680_cold', 'PX-680', '冷调'),
    ('time-zero', 'Time Zero Expired', 'Polaroid', 'instant_consumer/polaroid_time_zero_expired', 'Time Zero Expired', '过期风格'),
    ('fp100c', 'FP-100C · 撕拉片风格', 'Fujifilm', 'instant_pro/fuji_fp-100c', 'FP-100C · 撕拉片风格', '原版'),
    ('fp3000b', 'FP-3000B · 黑白撕拉片风格', 'Fujifilm', 'instant_pro/fuji_fp-3000b', 'FP-3000B · 黑白撕拉片风格', '黑白'),
    ('669', '669 · 撕拉片风格', 'Polaroid', 'instant_pro/polaroid_669', '669 · 撕拉片风格', '原版'),
    ('690', '690', 'Polaroid', 'instant_pro/polaroid_690', '690', '原版'),
    ('690-warm', '690 Warm', 'Polaroid', 'instant_pro/polaroid_690_warm', '690', '暖调'),
    ('690-cold', '690 Cold', 'Polaroid', 'instant_pro/polaroid_690_cold', '690', '冷调'),
    ('669-cold', '669 Cold', 'Polaroid', 'instant_pro/polaroid_669_cold', '669 · 撕拉片风格', '冷调'),
    ('665', '665 BW', 'Polaroid', 'instant_pro/polaroid_665', '665 BW', '黑白'),
    ('px100uv-warm', 'PX-100UV+ Warm', 'Polaroid', 'instant_consumer/polaroid_px-100uv+_warm', 'PX-100UV+', '暖调'),
    ('px100uv-cold', 'PX-100UV+ Cold', 'Polaroid', 'instant_consumer/polaroid_px-100uv+_cold', 'PX-100UV+', '冷调'),
    ('time-zero-cold', 'Time Zero Expired Cold', 'Polaroid', 'instant_consumer/polaroid_time_zero_expired_cold', 'Time Zero Expired', '冷调'),
    ('664', '664 BW', 'Polaroid', 'bw/polaroid_664', '664 BW', '黑白'),
    ('667', '667 BW', 'Polaroid', 'bw/polaroid_667', '667 BW', '黑白'),
    ('672', '672 BW', 'Polaroid', 'bw/polaroid_672', '672 BW', '黑白'),
]
records=[]
for key,label,brand,path,group,variant in items:
 raw=(root/'cubes'/f'{key}.cube').read_bytes();edge,data=packed_cube(raw.decode('utf8'))
 (root/'luts'/f'{key}.clut').write_bytes(data)
 source=f'https://github.com/YahiaAngelo/Film-Luts/blob/{pin}/luts/{path}.cube'
 records.append(dict(id='instant-open-'+key,label=label,brand=brand,medium='INSTANT',camera='',cameras=[],input='开放即显色彩 · sRGB 风格模拟，非机型校色',needsAdapter=False,group=group,asset=f'duo/instant-open/luts/{key}.clut',hash=hashlib.sha256(raw).hexdigest(),packedSha256=hashlib.sha256(data).hexdigest(),edge=edge,mono=variant=='黑白',credit='Pat David / G’MIC；YahiaAngelo CUBE 转换 · CC BY-SA 4.0 + MIT',curator='Pat David / G’MIC',variant=variant,source=source,sourceCommit=pin,category='开放即显风格'))
(root/'looks.json').write_text(json.dumps(records,ensure_ascii=False,indent=2),encoding='utf8')
print('Prepared',len(records),'open instant looks')
