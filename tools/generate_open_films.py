from pathlib import Path
import sys,os,json,hashlib,subprocess
root=Path(__file__).resolve().parents[1]
repo=root/'research/open-luts/spectral_film_lut'
sys.path.insert(0,str(repo/'src'))
os.environ.setdefault('MPLBACKEND','Agg')
import numpy as np
import colour
from spectral_film_lut.film_spectral import FilmSpectral
from spectral_film_lut.core.utils import create_lut
from spectral_film_lut.data.negative_film.kodak_5207 import KODAK_5207
from spectral_film_lut.data.negative_film.kodak_5219 import KODAK_5219
from spectral_film_lut.data.print_film.kodak_2383 import KODAK_2383
out=root/'research/open-luts/generated';out.mkdir(exist_ok=True)
commit=subprocess.check_output(['git','-C',str(repo),'rev-parse','HEAD'],text=True).strip()
manifest=[]
print('Preparing print stock',flush=True)
print_film=FilmSpectral(KODAK_2383)
for code,stock in [('5207',KODAK_5207),('5219',KODAK_5219)]:
 print('Generating '+code,flush=True)
 negative=FilmSpectral(stock)
 table=create_lut(negative,print_film,lut_size=33,cube=False,mode='full',input_colorspace='sRGB',output_gamut='Rec. 709',gamma_func='sRGB',exp_kelvin=6500,upsampling_method='Simple Matrix')
 assert table.shape==(33,33,33,3) and np.isfinite(table).all()
 table=np.clip(table,0,1)
 path=out/('kodak-'+code+'-open.cube')
 title='Kodak VISION3 '+code+' / Spectral Film LUT / Curtayn sRGB'
 header='# Generated from Jan Lohse spectral_film_lut (MIT)\n# Source: https://github.com/JanLohse/spectral_film_lut\n# Source revision: '+commit+'\n# Recipe: '+code+' -> Kodak 2383; input sRGB; output sRGB; Simple Matrix upsampling\nTITLE "'+title+'"\nLUT_3D_SIZE 33\nDOMAIN_MIN 0 0 0\nDOMAIN_MAX 1 1 1\n'
 with path.open('w',encoding='utf-8',newline='\n') as f:
  f.write(header)
  for b in range(33):
   for g in range(33):
    for r in range(33):f.write('%.7f %.7f %.7f\n'%tuple(table[r,g,b]))
 manifest.append(dict(code=code,path=str(path.relative_to(root)),sha256=hashlib.sha256(path.read_bytes()).hexdigest(),source='https://github.com/JanLohse/spectral_film_lut',sourceCommit=commit,license='MIT',size=33,input='sRGB',output='sRGB',printStock='Kodak 2383',upsampling='Simple Matrix',gridMin=table.min(axis=(0,1,2)).tolist(),gridMax=table.max(axis=(0,1,2)).tolist(),neutralSamples=[table[i,i,i].tolist() for i in [0,8,16,24,32]]))
 print('Completed '+code,manifest[-1]['sha256'],flush=True)
out.joinpath('manifest.json').write_text(json.dumps(manifest,indent=2),encoding='utf-8')
