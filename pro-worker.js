'use strict';
const PY='https://cdn.jsdelivr.net/pyodide/v0.27.7/full/';
const SOURCE='https://cdn.jsdelivr.net/gh/LingDong-/linedraw@3aedc2f61d0ef3a3eb2e1ba18b933cbcd95a44ad/';
let py;
const status=message=>postMessage({type:'status',message});
async function init(){if(py)return;status('Loading Python runtime…');importScripts(PY+'pyodide.js');const p=await loadPyodide({indexURL:PY,stdout:s=>status(s),stderr:s=>status(s)});status('Loading Pillow…');await p.loadPackage('pillow');status('Loading original linedraw modules…');p.FS.mkdir('/linedraw');await Promise.all(['linedraw.py','filters.py','strokesort.py','perlin.py','util.py','LICENSE'].map(async file=>{const response=await fetch(SOURCE+file);if(!response.ok)throw Error('Cannot load upstream '+file+': '+response.status);p.FS.writeFile('/linedraw/'+file, new Uint8Array(await response.arrayBuffer()));}));await p.runPythonAsync("import sys\nsys.path.insert(0, '/linedraw')\nimport linedraw\nimport json, random\nfrom PIL import Image");py=p;}
self.onmessage=async ({data})=>{try{await init();py.FS.writeFile('/ref.png',new Uint8Array(data.png));py.globals.set('size_arg',data.size);py.globals.set('style_arg',data.style);status('Running original contour and hatch engine…');const result=await py.runPythonAsync(`
random.seed(7)
# The original engine operates on a fixed output width, so keep long side bounded.
im=Image.open('/ref.png')
w,h=im.size
linedraw.resolution=max(24,round(int(size_arg)*w/max(w,h)))
linedraw.no_cv=True
linedraw.show_bitmap=False
linedraw.draw_contours=style_arg != 'hatch'
linedraw.draw_hatch=style_arg != 'contours'
linedraw.contour_simplify=1 if int(size_arg)>=1024 else 2
linedraw.hatch_size=16 if int(size_arg)<=768 else 20
linedraw.export_path='/out.svg'
# Avoid artificial Perlin displacement to preserve the source geometry more closely.
linedraw.perlin.noise=lambda *args: 0
# Reduce the quadratic nearest-neighbor ordering cost in the web worker; original generation stays intact.
linedraw.sortlines=lambda paths: paths
lines=linedraw.sketch('/ref.png')
W=linedraw.resolution
H=max(3,round(W*h/w))
paths=[]
for line in lines:
    points=[]
    for x,y in line:
        q=[max(0,min(W-1,float(x))),max(0,min(H-1,float(y)))]
        if not points or q!=points[-1]: points.append(q)
    if len(points)>1: paths.append(points)
json.dumps(dict(version=1,width=W,height=H,paths=paths),allow_nan=False)
`);postMessage({type:'done',job:JSON.parse(result)});}catch(e){postMessage({type:'error',message:String(e)});}};
