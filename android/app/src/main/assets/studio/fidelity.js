/* SWITZ 4.3: deterministic distance-band contour planner with residual coverage.
 * All coordinates refer to the imported raster. No random painting or remote model.
 * Fixed-width strokes are an approximation; brush width and colours must match in ibisPaint.
 */
(function(root){'use strict';
const lum=(r,g,b)=>.299*r+.587*g+.114*b, clamp=(x,a,b)=>Math.max(a,Math.min(b,x));
const hex=c=>'#'+c.map(x=>Math.round(x).toString(16).padStart(2,'0')).join('').toUpperCase();
function simplify(p,tol){if(p.length<=2)return p;let keep=new Uint8Array(p.length);keep[0]=keep[p.length-1]=1;let todo=[[0,p.length-1]],t2=tol*tol;while(todo.length){let [a,b]=todo.pop(),x=p[a][0],y=p[a][1],dx=p[b][0]-x,dy=p[b][1]-y,den=dx*dx+dy*dy,best=t2,k=-1;for(let i=a+1;i<b;i++){let u=p[i][0]-x,v=p[i][1]-y,t=den?clamp((u*dx+v*dy)/den,0,1):0,d=(u-t*dx)**2+(v-t*dy)**2;if(d>best){best=d;k=i}}if(k>=0){keep[k]=1;todo.push([a,k],[k,b])}}return p.filter((_,i)=>keep[i])}
function generate(rgba,w,h,quality,style='both',opt={}){
 if(w<3||h<3||rgba.length!==4*w*h)throw Error('Invalid raster dimensions');
 const n=w*h,width=clamp(Number(opt.width)||2.4,1.2,12),radius=width/2,step=Math.max(1.1,width*.63),labels=new Uint8Array(n),paths=[],ids=[],dist=new Float32Array(n),band=new Uint16Array(n),covered=new Uint8Array(n),stride=w+1;let segments=0,total=0,chroma=0;
 const isPalette=opt.color!=='ink',count=clamp(Number(opt.colors)||12,4,16)|0;
 for(let i=0;i<rgba.length;i+=64){chroma+=Math.max(rgba[i],rgba[i+1],rgba[i+2])-Math.min(rgba[i],rgba[i+1],rgba[i+2]);total++}
 let colors;if(!isPalette)colors=[[0,0,0]];else if(chroma/Math.max(1,total)<9)colors=Array.from({length:count},(_,i)=>{let v=Math.round(255*i/(count-1));return [v,v,v]});else {colors=root.SWITZTone.palette(rgba,w,h,count).colors.map(c=>c.slice(0,3));if(!colors.length)throw Error('Palette extraction failed');colors.sort((a,b)=>lum(...a)-lum(...b));}
 for(let i=0;i<n;i++){let a=rgba[4*i],b=rgba[4*i+1],c=rgba[4*i+2];if(Math.min(a,b,c)>=245||(!isPalette&&lum(a,b,c)>=125)){labels[i]=255;continue;}let best=Infinity,idx=0;for(let k=0;k<colors.length;k++){let q=colors[k],d=(a-q[0])**2+(b-q[1])**2+(c-q[2])**2;if(d<best){best=d;idx=k}}labels[i]=colors[idx].every(v=>v>=245)?255:idx;}
 // Remove isolated low-contrast quantization specks without blurring strong edges.
 if(isPalette){const old=labels.slice();for(let y=1;y<h-1;y++)for(let x=1;x<w-1;x++){let i=y*w+x,a=old[i];if(a===255)continue;let q=[old[i-1],old[i+1],old[i-w],old[i+w]];if(q.includes(a))continue;for(let v of q){if(v===255||q.filter(z=>z===v).length<3)continue;let c=colors[a],d=colors[v];if(Math.hypot(c[0]-d[0],c[1]-d[1],c[2]-d[2])<45)labels[i]=v;break;}}}
 const stamp=(x,y,id)=>{for(let yy=Math.max(0,Math.ceil(y-radius));yy<=Math.min(h-1,Math.floor(y+radius));yy++)for(let xx=Math.max(0,Math.ceil(x-radius));xx<=Math.min(w-1,Math.floor(x+radius));xx++)if(labels[yy*w+xx]===id&&(xx-x)**2+(yy-y)**2<=radius*radius+.15)covered[yy*w+xx]=1;};
 function emit(raw,id){let p=simplify(raw,Math.min(1.05,width*.32)).map(([x,y])=>[Math.round(clamp(x,0,w-1)*10)/10,Math.round(clamp(y,0,h-1)*10)/10]);if(p.length<2)p.push(p[0].slice());let chunk=[p[0]],len=0;const push=()=>{if(chunk.length<2)return;segments+=chunk.length-1;if(segments>120000||paths.length>=120000)throw Error('Reference exceeds safe gesture budget. Choose a wider brush or lower quality. No partial export.');paths.push(chunk);ids.push(id);};
 for(let k=1;k<p.length;k++){let a=p[k-1],b=p[k],l=Math.hypot(b[0]-a[0],b[1]-a[1]);if(chunk.length>=120||len+l>1800){push();chunk=[a];len=0;}chunk.push(b);len+=l;let s=Math.max(1,Math.ceil(l/Math.max(.5,radius*.55)));for(let j=0;j<=s;j++)stamp(a[0]+(b[0]-a[0])*j/s,a[1]+(b[1]-a[1])*j/s,id);}push();}
 for(let id=0;id<colors.length;id++){
  let minx=w,miny=h,maxx=-1,maxy=-1;for(let i=0;i<n;i++){let on=labels[i]===id;dist[i]=on?1e6:0;band[i]=0;if(on){let x=i%w,y=(i/w)|0;if(x<minx)minx=x;if(x>maxx)maxx=x;if(y<miny)miny=y;if(y>maxy)maxy=y;}}
  if(maxx<0)continue;minx=Math.max(0,minx-1);maxx=Math.min(w-1,maxx+1);miny=Math.max(0,miny-1);maxy=Math.min(h-1,maxy+1);
  // Chamfer distance to nearest pixel outside this colour region, including image perimeter.
  for(let y=miny;y<=maxy;y++)for(let x=minx;x<=maxx;x++){let i=y*w+x;if(!dist[i])continue;let d=dist[i];if(x===0||y===0||x===w-1||y===h-1)d=1;if(x)d=Math.min(d,dist[i-1]+1);if(y){d=Math.min(d,dist[i-w]+1);if(x)d=Math.min(d,dist[i-w-1]+1.4142);if(x<w-1)d=Math.min(d,dist[i-w+1]+1.4142);}dist[i]=d;}
  for(let y=maxy;y>=miny;y--)for(let x=maxx;x>=minx;x--){let i=y*w+x;if(!dist[i])continue;let d=dist[i];if(x<w-1)d=Math.min(d,dist[i+1]+1);if(y<h-1){d=Math.min(d,dist[i+w]+1);if(x)d=Math.min(d,dist[i+w-1]+1.4142);if(x<w-1)d=Math.min(d,dist[i+w+1]+1.4142);}dist[i]=d;let v=d-.5;if(v>=radius*.85)band[i]=1+Math.floor((v-radius*.85)/step);}
  // Build nested offset contours. Each shared grid edge is emitted once per band transition.
  const levels=new Map();function edge(a,b,lo,hi){for(let k=lo+1;k<=hi;k++){if(style==='contours'&&k>1)continue;let g=levels.get(k);if(!g){g=new Map();levels.set(k,g);}if(!g.has(a))g.set(a,[]);if(!g.has(b))g.set(b,[]);g.get(a).push(b);g.get(b).push(a);}}
  const get=(x,y)=>x<0||x>=w||y<0||y>=h?0:band[y*w+x];
  for(let y=miny;y<=maxy+1;y++)for(let x=minx;x<=maxx+1;x++){if(x<=w&&y<h){let a=get(x-1,y),b=get(x,y);if(a!==b)edge(y*stride+x,(y+1)*stride+x,Math.min(a,b),Math.max(a,b));}if(y<=h&&x<w){let a=get(x,y-1),b=get(x,y);if(a!==b)edge(y*stride+x,y*stride+x+1,Math.min(a,b),Math.max(a,b));}}
  const xy=k=>[k%stride-.5,Math.floor(k/stride)-.5];
  for(const k of [...levels.keys()].sort((a,b)=>a-b)){const g=levels.get(k);for(const [start,links] of g){while(links.length){let cur=start,raw=[xy(cur)],prev=-1;while(g.get(cur).length){let a=g.get(cur),next=a[0];if(a.length>1&&prev>=0){let [px,py]=xy(prev),[cx,cy]=xy(cur),best=-Infinity;for(let v of a){let [vx,vy]=xy(v),dot=(cx-px)*(vx-cx)+(cy-py)*(vy-cy);if(dot>best){best=dot;next=v}}}a.splice(a.indexOf(next),1);let back=g.get(next);back.splice(back.indexOf(cur),1);prev=cur;cur=next;raw.push(xy(cur));if(cur===start||raw.length>=8000)break;}if(raw.length>1)emit(raw,id);}}}
  // Thin structures and residual islands: follow connected uncovered pixels, never jump across another colour.
  // A brush-sized mark is used only where the offset contours did not cover the original region.
  if(style!=='contours'||isPalette){for(let y=miny;y<=maxy;y++)for(let x=minx;x<=maxx;x++){let i=y*w+x;if(labels[i]!==id||covered[i])continue;let p=[[x,y]],cx=x,cy=y;stamp(cx,cy,id);for(let k=0;k<120;k++){let best=null,score=-Infinity;let reach=Math.max(2,Math.round(radius*2.7));for(let dy=-reach;dy<=reach;dy++)for(let dx=-reach;dx<=reach;dx++){if(!dx&&!dy)continue;let nx=cx+dx,ny=cy+dy;if(nx<0||nx>=w||ny<0||ny>=h)continue;let j=ny*w+nx;if(labels[j]!==id||covered[j])continue;let d=Math.hypot(dx,dy);if(d>reach*1.42)continue;let ok=true;for(let t=1;t<Math.ceil(d);t++){let a=Math.round(cx+dx*t/d),b=Math.round(cy+dy*t/d);if(labels[b*w+a]!==id){ok=false;break}}if(!ok)continue;let s=dist[j]-.13*d;if(p.length>1){let q=p[p.length-2],vx=cx-q[0],vy=cy-q[1];s+=.6*(vx*dx+vy*dy)/(Math.hypot(vx,vy)*d||1);}if(s>score){score=s;best=[nx,ny]}}if(!best)break;let [nx,ny]=best,l=Math.max(1,Math.ceil(Math.hypot(nx-cx,ny-cy)));for(let t=0;t<=l;t++)stamp(cx+(nx-cx)*t/l,cy+(ny-cy)*t/l,id);p.push(best);cx=nx;cy=ny;}if(p.length===1)p.push(p[0].slice());emit(p,id);}}
 }
 if(!paths.length)throw Error('No drawable marks. The reference may be blank.');return {version:isPalette?2:1,width:w,height:h,strokeWidth:width,paths,...(isPalette?{palette:colors.map(hex),colors:ids,paletteSource:'SWITZ contour fidelity 4.3'}:{}),engine:'fidelity-4.3'};
}
root.SWITZFidelity={generate};if(typeof module!=='undefined')module.exports=root.SWITZFidelity;
})(globalThis);
