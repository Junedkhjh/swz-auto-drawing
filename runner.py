#!/usr/bin/env python3
"""SWZ local ibisPaint X drawing runner. Standard library only."""
import argparse, json, math, re, subprocess, sys, time
from pathlib import Path
PACKAGE = 'jp.ne.ibis.ibispaintx.app'

def load_job(path):
    if Path(path).stat().st_size > 20_000_000: raise ValueError('Job too large')
    j=json.loads(Path(path).read_text()); w,h=j['width'],j['height']
    if j.get('version')!=1 or type(w)!=int or type(h)!=int or not(3<=w<=4096 and 3<=h<=4096): raise ValueError('Invalid job size/version')
    paths=j['paths']; count=0
    if not isinstance(paths,list) or not paths: raise ValueError('Empty drawing')
    for p in paths:
        if not isinstance(p,list) or len(p)<2: raise ValueError('Invalid path')
        count+=len(p)-1
        for q in p:
            if not isinstance(q,list) or len(q)!=2 or any(type(v) not in (int,float) or not math.isfinite(v) for v in q) or not(0<=q[0]<w and 0<=q[1]<h): raise ValueError('Invalid coordinate')
    if count>50000: raise ValueError('Too many segments; reduce detail')
    return w,h,paths

def fit(w,h,box,paths):
    x1,y1,x2,y2=box; scale=min((x2-x1)/(w-1),(y2-y1)/(h-1)); ox=x1+((x2-x1)-(w-1)*scale)/2; oy=y1+((y2-y1)-(h-1)*scale)/2
    return [[(round(ox+x*scale),round(oy+y*scale)) for x,y in p] for p in paths]

def main():
    p=argparse.ArgumentParser(description=__doc__); p.add_argument('job'); p.add_argument('--device'); p.add_argument('--box',nargs=4,type=int,metavar=('LEFT','TOP','RIGHT','BOTTOM')); p.add_argument('--run',action='store_true',help='Enable actual touches; default dry run'); p.add_argument('--delay',type=int,default=10); p.add_argument('--limit',type=int,default=0,help='Limit segments for first test'); p.add_argument('--duration',type=int,default=100); args=p.parse_args()
    w,h,paths=load_job(args.job); adb=['adb'];
    if args.device: adb+=['-s',args.device]
    else:
        lines=subprocess.check_output(adb+['devices'],text=True,timeout=10).splitlines()[1:]; devices=[l.split()[0] for l in lines if len(l.split())>=2 and l.split()[1]=='device']
        if len(devices)!=1: raise RuntimeError('Connect one ADB device or specify --device')
        adb+=['-s',devices[0]]
    def shell(*a): return subprocess.check_output(adb+['shell',*a],text=True,timeout=12)
    size=shell('wm','size'); matches=re.findall(r'(\d+)x(\d+)',size)
    if not matches: raise RuntimeError('Screen size unavailable')
    sw,sh=map(int,matches[-1]); print(f'Device screen: {sw}x{sh}. Portrait only. Canvas box must be inside the visible drawing area.');
    box=args.box or list(map(int,input('Canvas LEFT TOP RIGHT BOTTOM (screen pixels): ').split()))
    if len(box)!=4 or not(0<=box[0]<box[2]<sw and 0<=box[1]<box[3]<sh): raise ValueError('Invalid canvas box')
    pts=fit(w,h,box,paths); seg=[(a,b) for path in pts for a,b in zip(path,path[1:]) if a!=b]; seg=seg[:args.limit] if args.limit>0 else seg
    print(f'{len(paths)} paths, {len(seg)} swipes; bounds {box}; first segments {seg[:3]}')
    if not args.run: print('Dry run only. No touches sent. Add --run to draw.'); return
    if not (5<=args.delay<=60 and 50<=args.duration<=1000): raise ValueError('Delay must be 5–60; duration 50–1000 ms')
    if input('Confirm blank ibisPaint X canvas, brush selected, correct bounds. Type DRAW: ')!='DRAW': return
    print(f'Open ibisPaint X within {args.delay} seconds. Stop with Ctrl+C or by switching away from ibisPaint X.'); time.sleep(args.delay)
    for i,(a,b) in enumerate(seg):
        # Check actual foreground before every swipe; never send touches into a different app.
        focus=shell('dumpsys','window','windows'); active=[l for l in focus.splitlines() if 'mCurrentFocus=' in l]
        if not active or not any(PACKAGE+'/' in l for l in active): raise RuntimeError('ibisPaint X is not foreground; stopped')
        shell('input','swipe',str(a[0]),str(a[1]),str(b[0]),str(b[1]),str(args.duration))
        if i%25==0 or i+1==len(seg): print(f'{i+1}/{len(seg)}',flush=True)
    print('Drawing complete.')
if __name__=='__main__':
    try: main()
    except KeyboardInterrupt: print('\nStopped.'); sys.exit(130)
    except (OSError,ValueError,KeyError,TypeError,RuntimeError,subprocess.SubprocessError) as e: print('Error:',e,file=sys.stderr); sys.exit(1)
