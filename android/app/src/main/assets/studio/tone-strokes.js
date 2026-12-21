/* SWITZ 4.2: image-guided ink/colour strokes, with a calibrated fixed-width preview.
 * Solid regions use connected overlapping sweeps; midtones use curved local flow.
 * Optional bundled ImageTracerJS 1.2.6 (Unlicense) supplies a source palette.
 */
(function(root){'use strict';
const clamp=(x,a,b)=>Math.max(a,Math.min(b,x)),lum=(r,g,b)=>.299*r+.587*g+.114*b;
const hex=c=>'#'+c.map(x=>Math.round(x).toString(16).padStart(2,'0')).join('').toUpperCase();
function rng(){let z=31337;return()=>((z=(Math.imul(z,1664525)+1013904223)>>>0)/4294967296)}
function palette(rgba,w,h,n){if(root.ImageTracer){try{const p=root.ImageTracer.imagedataToTracedata({data:rgba,width:w,height:h},{numberofcolors:n,colorsampling:2,colorquantcycles:3,pathomit:12,ltres:1,qtres:1}).palette;return {colors:p.map(c=>[c.r,c.g,c.b]),source:'ImageTracerJS 1.2.6'};}catch(e){/* deterministic fallback */}}
 let hist=new Map();for(let i=0;i<rgba.length;i+=8){let r=rgba[i],g=rgba[i+1],b=rgba[i+2],k=(r>>4)*256+(g>>4)*16+(b>>4),v=hist.get(k)||[0,0,0,0];v[0]+=r;v[1]+=g;v[2]+=b;v[3]++;hist.set(k,v)}let a=[...hist.values()].sort((a,b)=>b[3]-a[3]),out=[];for(let v of a){let c=v.slice(0,3).map(x=>Math.round(x/v[3]));if(out.every(d=>Math.hypot(...d.map((x,k)=>x-c[k]))>25))out.push(c);if(out.length>=n)break}return {colors:out,source:'SWITZ local palette'};}
function generate(rgba,w,h,quality,style='both',opt={}){
 const rand=rng(),n=w*h,gray=new Uint8Array(n),ang=new Float32Array(n),strength=new Float32Array(n),gx=new Float32Array(n),gy=new Float32Array(n),ink=new Uint8Array(n);for(let i=0;i<n;i++)gray[i]=Math.round(lum(rgba[4*i],rgba[4*i+1],rgba[4*i+2]));
 for(let y=1;y<h-1;y++)for(let x=1;x<w-1;x++){let i=y*w+x;gx[i]=(gray[i+1]-gray[i-1])*.5;gy[i]=(gray[i+w]-gray[i-w])*.5;}
 for(let y=0;y<h;y++)for(let x=0;x<w;x++){let a=0,b=0,c=0,i=y*w+x;for(let dy=-2;dy<=2;dy+=2)for(let dx=-2;dx<=2;dx+=2){let k=clamp(y+dy,0,h-1)*w+clamp(x+dx,0,w-1),u=gx[k],v=gy[k];a+=u*u;b+=u*v;c+=v*v;}ang[i]=.5*Math.atan2(2*b,a-c)+Math.PI/2;strength[i]=Math.sqrt((a+c)/9);}
 let width=clamp(Number(opt.width)||Math.max(1.8,quality/320),1.2,12),radius=width/2,paths=[],ids=[],segments=0;const MAX=120000;
 let color=opt.color==='palette',pal=color?palette(rgba,w,h,Math.min(16,Math.max(4,Number(opt.colors)||8))):{colors:[[0,0,0]],source:'Monochrome'};if(color){let chroma=0,samples=0;for(let i=0;i<rgba.length;i+=64){chroma+=Math.max(rgba[i],rgba[i+1],rgba[i+2])-Math.min(rgba[i],rgba[i+1],rgba[i+2]);samples++;}if(chroma/Math.max(1,samples)<9){let m=Math.min(16,Math.max(4,Number(opt.colors)||8));pal={colors:Array.from({length:m},(_,i)=>{let v=Math.round(255*i/(m-1));return [v,v,v]}),source:'SWITZ calibrated grayscale'};}}let colors=pal.colors.map(hex),labels=new Uint8Array(n),ranks=pal.colors.map((c,i)=>i).sort((a,b)=>lum(...pal.colors[a])-lum(...pal.colors[b]));
 if(color){for(let i=0;i<n;i++){let best=Infinity,k=0;for(let j=0;j<pal.colors.length;j++){let c=pal.colors[j],d=(rgba[4*i]-c[0])**2+(rgba[4*i+1]-c[1])**2+(rgba[4*i+2]-c[2])**2;if(d<best){best=d;k=j}}labels[i]=k;}}
 const at=(x,y)=>clamp(Math.round(y),0,h-1)*w+clamp(Math.round(x),0,w-1), inside=(x,y)=>x>=0&&y>=0&&x<=w-1&&y<=h-1;
 function add(p,id=0){if(p.length<2)return;let q=p.map(a=>a.map(x=>Math.round(x*10)/10)).map(a=>[clamp(a[0],0,w-1),clamp(a[1],0,h-1)]);if(segments+q.length-1>MAX)throw Error('Stroke budget exceeded. Choose a wider brush or lower quality; no partial job exported.');paths.push(q);ids.push(id);segments+=q.length-1;}
 function stamp(x,y){let r=radius;for(let yy=Math.max(0,Math.floor(y-r));yy<=Math.min(h-1,Math.ceil(y+r));yy++)for(let xx=Math.max(0,Math.floor(x-r));xx<=Math.min(w-1,Math.ceil(x+r));xx++)if((xx-x)**2+(yy-y)**2<=r*r+.2)ink[yy*w+xx]=1;}
 function mark(p){for(let j=1;j<p.length;j++){let a=p[j-1],b=p[j],l=Math.max(1,Math.ceil(Math.hypot(b[0]-a[0],b[1]-a[1])/Math.max(.7,radius*.55)));for(let k=0;k<=l;k++)stamp(a[0]+(b[0]-a[0])*k/l,a[1]+(b[1]-a[1])*k/l);}}
 function safeLine(a,b,mask){let l=Math.max(1,Math.ceil(Math.hypot(b[0]-a[0],b[1]-a[1])));for(let i=0;i<=l;i++){let x=a[0]+(b[0]-a[0])*i/l,y=a[1]+(b[1]-a[1])*i/l;if(!inside(x,y)||!mask(at(x,y)))return false;}return true;}
 // A connected brush sweep across overlapping rows. No hatch gaps in solid interior.
 function fill(mask,id){let gap=Math.max(.9,width*.70),previous=[],active=[];for(let yf=radius*.35;yf<h;yf+=gap){let y=Math.min(h-1,yf),runs=[];let start=-1;for(let x=0;x<=w;x++){let on=x<w&&mask(at(x,y));if(on&&start<0)start=x;if(!on&&start>=0){let end=x-1;let a=Math.min(end,start+radius*.35),b=Math.max(a,end-radius*.35);if(b-a<.15){a=Math.max(0,(start+end)/2-.12);b=Math.min(w-1,a+.24);}runs.push([[a,y],[b,y]]);start=-1;}}
 const used=new Set();let next=[];for(let run of runs){let best=-1,bd=Infinity,reverse=false;for(let j=0;j<previous.length;j++){if(used.has(j))continue;let p=previous[j],last=p[p.length-1];for(let k=0;k<2;k++){let d=Math.hypot(last[0]-run[k][0],last[1]-run[k][1]);if(d<bd&&d<=gap*2.4&&p.length<24&&p.reduce((sum,q,i)=>i?sum+Math.hypot(q[0]-p[i-1][0],q[1]-p[i-1][1]):0,0)<3500&&safeLine(last,run[k],mask)){best=j;bd=d;reverse=k===1}}}if(reverse)run.reverse();if(best>=0){used.add(best);let p=previous[best];p.push(...run);next.push(p)}else next.push(run)}for(let j=0;j<previous.length;j++)if(!used.has(j)){add(previous[j],id);if(!color)mark(previous[j]);}previous=next;}
 for(let p of previous){add(p,id);if(!color)mark(p);}}
 const paper=i=>rgba[4*i]>=245&&rgba[4*i+1]>=245&&rgba[4*i+2]>=245;
 if(color){ // Opaque palette regions: dark-to-light (same order in preview and native job). Preserve original near-white paper.
  for(let id of ranks){if(pal.colors[id].every(v=>v>=248))continue;fill(i=>labels[i]===id&&!paper(i),id);}
 }else{
  if(style!=='hatch'&&root.SWZEngine){const e=root.SWZEngine.generate(gray,w,h,{mode:'edge',threshold:quality>=768?179:165,minlength:quality>=768?2:4});let ep=e.paths.sort((a,b)=>b.length-a.length);for(let p of ep){ // Keep contour centre-lines on actual ink, not the light side of a contrast edge.
     let run=[]; const flush=()=>{if(run.length>=2){add(run);mark(run);}run=[];};
     for(let j=1;j<p.length;j++){const a=p[j-1],b=p[j],steps=Math.max(1,Math.ceil(Math.hypot(b[0]-a[0],b[1]-a[1])));let last=null;for(let k=0;k<=steps;k++){let x=a[0]+(b[0]-a[0])*k/steps,y=a[1]+(b[1]-a[1])*k/steps;if(gray[at(x,y)]<125&&!paper(at(x,y))){if(!last){const q=run[run.length-1];if(!q||Math.hypot(q[0]-x,q[1]-y)>.001)run.push([x,y]);}last=[x,y];}else{if(last){let q=run[run.length-1];if(Math.hypot(q[0]-last[0],q[1]-last[1])>.001)run.push(last);last=null;}flush();}}if(last){let q=run[run.length-1];if(Math.hypot(q[0]-last[0],q[1]-last[1])>.001)run.push(last);}}flush();}
}
  if(style!=='contours'){
   fill(i=>gray[i]<72,0);
   // Residual tone strokes: randomized sampling, local structure-tensor tangent,
   // stop at tonal boundary, overlap only as darkness requires.
   const cell=Math.max(3,width*2.2),candidates=[];for(let y=0;y<h;y+=cell)for(let x=0;x<w;x+=cell){let px=Math.min(w-1,x+rand()*cell),py=Math.min(h-1,y+rand()*cell),k=at(px,py);if(gray[k]>=72&&gray[k]<218)candidates.push([px,py,rand()]);}candidates.sort((a,b)=>a[2]-b[2]);
   for(let round=0;round<1;round++)for(let item of candidates){let x=clamp(item[0]+(round?(rand()-.5)*cell:0),0,w-1),y=clamp(item[1]+(round?(rand()-.5)*cell:0),0,h-1),i=at(x,y),v=gray[i],dark=(255-v)/255;if(v<72||v>=218||ink[i]||rand()>dark*dark*.90)continue;let a=strength[i]>5?ang[i]:-.8+Math.sin(x*.018+y*.009)*.55+(rand()-.5)*.6,len=width*(.75+dark*2.0+rand()*.8),p=[[x,y]];
    for(let dir of [-1,1]){let side=[],px=x,py=y,prev=a+(dir<0?Math.PI:0);for(let k=0;k<5;k++){let ix=at(px,py),t=strength[ix]>5?ang[ix]:prev;if(Math.cos(t-prev)<0)t+=Math.PI;prev=Math.atan2(.72*Math.sin(prev)+.28*Math.sin(t),.72*Math.cos(prev)+.28*Math.cos(t));let nx=px+Math.cos(prev)*len/5,ny=py+Math.sin(prev)*len/5;if(!inside(nx,ny))break;let j=at(nx,ny);if(Math.abs(gray[j]-v)>20||gray[j]>218||gray[j]<72)break;side.push([nx,ny]);px=nx;py=ny;}if(dir<0)p=side.reverse().concat(p);else p.push(...side);}
    if(p.length>1){add(p);mark(p);}
   }
  }
 }
 if(!paths.length)throw Error('No drawable strokes.');return {version:color?2:1,width:w,height:h,strokeWidth:width,paths, ...(color?{palette:colors,colors:ids,paletteSource:pal.source}:{})};
}
root.SWITZTone={generate,palette};if(typeof module!=='undefined')module.exports=root.SWITZTone;
})(globalThis);
