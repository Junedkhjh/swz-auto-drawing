/* SWITZ procedural, image-guided brush engine. No model or external dependencies. */
(function(root){'use strict';
const clamp=(x,a=0,b=255)=>Math.max(a,Math.min(b,x)),lum=(r,g,b)=>.299*r+.587*g+.114*b;
function rng(seed=137){return()=>{seed=(Math.imul(1664525,seed)+1013904223)>>>0;return seed/4294967296}}
function sample(data,w,h,x,y){let i=(clamp(Math.round(y),0,h-1)*w+clamp(Math.round(x),0,w-1))*4;return [data[i],data[i+1],data[i+2]]}
function palette(data,n=8){const hist=new Map();for(let i=0;i<data.length;i+=16){let r=data[i],g=data[i+1],b=data[i+2],k=(r>>5)*64+(g>>5)*8+(b>>5),v=hist.get(k)||[0,0,0,0];v[0]+=r;v[1]+=g;v[2]+=b;v[3]++;hist.set(k,v)}let entries=[...hist.values()].sort((a,b)=>b[3]-a[3]),out=[];for(let q of entries){let c=q.slice(0,3).map(v=>Math.round(v/q[3]));if(out.every(z=>dist(z,c)>26))out.push(c);if(out.length>=n)break}return out.sort((a,b)=>lum(...a)-lum(...b))}
function dist(a,b){return Math.hypot(a[0]-b[0],a[1]-b[1],a[2]-b[2])}
function autoStyle(data){let sat=0,mid=0,dark=0,n=0;for(let i=0;i<data.length;i+=32){let c=[data[i],data[i+1],data[i+2]],l=lum(...c);sat+=Math.max(...c)-Math.min(...c);if(l>38&&l<215)mid++;if(l<85)dark++;n++}if(sat/n<13){if(mid/n>.28&&dark/n>.08)return 'charcoal';return 'manhwa'}return 'painter'}
function adjusted(data,opt){let d=new Uint8ClampedArray(data),p=palette(data,12),factor=1+(opt.contrast||0)/100;for(let i=0;i<d.length;i+=4){let c=[d[i],d[i+1],d[i+2]],l=lum(...c);if(opt.color==='mono'||opt.style==='charcoal')c=[l,l,l];else if(opt.color==='soft')c=c.map(v=>l+(v-l)*.72);else if(opt.color==='limited'&&p.length)c=p.reduce((a,b)=>dist(a,c)<dist(b,c)?a:b);for(let k=0;k<3;k++)d[i+k]=clamp((c[k]-128)*factor+128+(opt.bright||0));d[i+3]=255}return d}
function field(data,w,h){let gray=new Float32Array(w*h),gx=new Float32Array(w*h),gy=new Float32Array(w*h),ang=new Float32Array(w*h),strength=new Float32Array(w*h);for(let i=0;i<gray.length;i++)gray[i]=lum(data[i*4],data[i*4+1],data[i*4+2]);for(let y=1;y<h-1;y++)for(let x=1;x<w-1;x++){let i=y*w+x;gx[i]=(gray[i+1]-gray[i-1]+.5*(gray[i-w+1]-gray[i-w-1]+gray[i+w+1]-gray[i+w-1]))/2;gy[i]=(gray[i+w]-gray[i-w]+.5*(gray[i+w-1]-gray[i-w-1]+gray[i+w+1]-gray[i-w+1]))/2}for(let y=0;y<h;y++)for(let x=0;x<w;x++){let a=0,b=0,c=0,i=y*w+x;for(let dy=-2;dy<=2;dy+=2)for(let dx=-2;dx<=2;dx+=2){let k=clamp(y+dy,0,h-1)*w+clamp(x+dx,0,w-1),u=gx[k],v=gy[k];a+=u*u;b+=u*v;c+=v*v}ang[i]=.5*Math.atan2(2*b,a-c)+Math.PI/2;strength[i]=Math.sqrt((a+c)/9)}return {ang,strength}}
function planStroke(x,y,r,pass,w,h,target,f,random,opt){let idx=y*w+x,angle=f.ang[idx],s=f.strength[idx];if(s<5)angle=-.6+(random()-.5)*.95;let len=r*(pass===0?2.6:pass>=4?1.25:2.0)*(s<10?1.15:.75),pts=[],base=sample(target,w,h,x,y);for(let t of [-1,1]){let px=x,py=y,prev=angle+(t<0?Math.PI:0),side=[];for(let i=0;i<4;i++){let q=clamp(Math.round(py),0,h-1)*w+clamp(Math.round(px),0,w-1),a=f.strength[q]>5?f.ang[q]:prev;if(Math.cos(a-prev)<0)a+=Math.PI;let vx=.65*Math.cos(prev)+.35*Math.cos(a),vy=.65*Math.sin(prev)+.35*Math.sin(a);prev=Math.atan2(vy,vx);let nx=px+Math.cos(prev)*len/4,ny=py+Math.sin(prev)*len/4;if(nx<0||ny<0||nx>=w||ny>=h||dist(sample(target,w,h,nx,ny),base)> (pass===0?120:pass===1?76:46))break;side.push([nx,ny]);px=nx;py=ny}if(t<0)pts=side.reverse();else pts.push([x,y],...side)}if(pts.length===1)pts.push([clamp(x+.5,0,w-1),y]);return {pts,r,base,s,pass}}
function renderStroke(ctx,stroke,target,prior,w,h,opt,random){const {pts,r,pass}=stroke,pressure=(opt.pressure??75)/100,opacity=(opt.opacity??85)/100,blend=(opt.blend??35)/100,soft=opt.style==='soft'?0.92:(opt.style==='ink'||opt.style==='manhwa')?.24:opt.style==='charcoal'?.72:.48;let softness=clamp(soft+blend*.27,0,1),total=0;for(let i=1;i<pts.length;i++)total+=Math.hypot(pts[i][0]-pts[i-1][0],pts[i][1]-pts[i-1][1]);let travelled=0,carry=null;ctx.save();for(let i=1;i<pts.length;i++){let a=pts[i-1],b=pts[i],d=Math.hypot(b[0]-a[0],b[1]-a[1]),steps=Math.max(1,Math.ceil(d/Math.max(.6,r*.44)));for(let j=0;j<=steps;j++){if(i>1&&j===0)continue;let t=j/steps,x=a[0]+(b[0]-a[0])*t,y=a[1]+(b[1]-a[1])*t,z=clamp((travelled+t*d)/Math.max(.01,total),0,1),taper=.45+.55*Math.sin(Math.PI*z)**.65,local=sample(target,w,h,x,y),old=sample(prior,w,h,x,y),dark=1-lum(...local)/255,p=(1-pressure)+pressure*taper*(.82+.3*dark),rad=Math.max(.65,r*p),mix=opt.smudge?blend*(pass===0?.10:.22):0;carry=carry?carry.map((v,k)=>v*.62+old[k]*.38):old;let c=local.map((v,k)=>Math.round(v*(1-mix)+(old[k]*.65+carry[k]*.35)*mix)),alpha=clamp(opacity*(.66+.29*dark)*(pass===0?1:pass===1?.92:.85)*(opt.style==='charcoal'?.78:1)*(.75+.25*taper),.08,1);if(opt.style==='charcoal'){alpha*=.75+.25*random();rad*=.77+.35*random()}let rgb=c.join(',');ctx.beginPath();if(softness>.35){let g=ctx.createRadialGradient(x,y,Math.max(0,rad*(1-softness)),x,y,rad);g.addColorStop(0,`rgba(${rgb},${alpha})`);g.addColorStop(1,`rgba(${rgb},0)`);ctx.fillStyle=g}else ctx.fillStyle=`rgba(${rgb},${alpha})`;ctx.arc(x,y,rad,0,Math.PI*2);ctx.fill();if(opt.style==='charcoal'&&rad>2&&random()>.55){ctx.fillStyle=`rgba(${rgb},${alpha*.28})`;ctx.fillRect(x+(random()-.5)*rad,y+(random()-.5)*rad,.9,.9)}}travelled+=d}ctx.restore()}
// Additional passes spend the stroke budget on visible local reconstruction error.
// No semantic face/eye model is used: fine edges receive a generic contrast priority.
const profiles={256:{r:[13,5,2.4],cap:4500},384:{r:[15,6,2.2,1.2],cap:9000},512:{r:[16,7,3,1.5],cap:15000},640:{r:[16,7,3,1.3,0.85],cap:24000},768:{r:[18,8,3.5,1.5,.85],cap:34000},896:{r:[19,8,3.5,1.6,.9,.66],cap:48000},1024:{r:[20,9,4,1.8,1,.68],cap:68000},1280:{r:[24,10,4.4,2,1.1,.72,.52],cap:100000}};
async function paint(ctx,source,w,h,opt={},hooks={}){
 const random=rng(),target=adjusted(source,opt),f=field(target,w,h),q=opt.quality||Math.max(w,h),profile=profiles[q]||profiles[640],ink=opt.style==='manhwa'||opt.style==='ink',rs=profile.r,frame=()=>new Promise(r=>setTimeout(r,0));
 const gray=new Float32Array(w*h);for(let i=0;i<gray.length;i++)gray[i]=lum(target[4*i],target[4*i+1],target[4*i+2]);
 const stages=['Underpainting','Form & colour','Dark masses & shadows','Contour refinement','Highlights & fine edges','Micro detail','Final detail'];
 ctx.fillStyle=opt.style==='charcoal'?'#eeeae2':'#f8f6ef';ctx.fillRect(0,0,w,h);let count=0;
 for(let pass=0;pass<rs.length;pass++){
  const r=rs[pass],step=Math.max(1,Math.round(r*(pass===0?.95:pass>=4?1.65:1.27))),min=[0,23,17,12,9,7,5][pass];let prior=ctx.getImageData(0,0,w,h).data,candidates=[];
  for(let y=0;y<h;y+=step)for(let x=0;x<w;x+=step){let xx=Math.min(w-1,x+Math.floor(random()*step)),yy=Math.min(h-1,y+Math.floor(random()*step)),i=yy*w+xx,a=sample(target,w,h,xx,yy),b=sample(prior,w,h,xx,yy),err=dist(a,b),edge=f.strength[i],dark=gray[i]<68;
   if(pass===0||err>min||(pass>=3&&opt.detailFocus!==false&&edge>18&&err>min*.55))candidates.push([xx,yy,err+Math.min(90,edge)*(pass>=3&&opt.detailFocus!==false?.7:.17)+(ink&&dark?14:0)+random()*3]);}
  candidates.sort((a,b)=>b[2]-a[2]);
  const weights=[.07,.12,.16,.19,.22,.24,.26],remaining=profile.cap-count,share=pass===rs.length-1?remaining:Math.min(remaining,Math.floor(profile.cap*weights[pass]));let limit=Math.min(candidates.length,share);
  for(let k=0;k<limit;k++){
   if(hooks.cancel?.())return {count,cancelled:true};let [x,y]=candidates[k],i=y*w+x,edge=f.strength[i],local=sample(target,w,h,x,y);
   if(k%224===0){prior=ctx.getImageData(0,0,w,h).data;hooks.progress?.((pass+k/Math.max(1,limit))/rs.length,count,stages[pass]);await frame();}
   if(pass>0&&dist(local,sample(prior,w,h,x,y))<min*.65)continue;
   let radius=Math.max(.48,r*(edge>22?(pass===0?.64:.65):1));
   let stroke=planStroke(x,y,radius,pass,w,h,target,f,random,opt);
   // Dark, coherent ink regions use higher pigment opacity; high-contrast edges get minimal drag.
   let dark=ink&&gray[i]<58;let localOpt={...opt,style:opt.style==='manhwa'?'ink':opt.style,opacity:dark?Math.min(100,(opt.opacity??85)+12):opt.opacity,blend:edge>25?Math.min(14,opt.blend??35):opt.blend,smudge:edge>25?false:opt.smudge};
   renderStroke(ctx,stroke,target,prior,w,h,localOpt,random);count++;
  }
  if(count>=profile.cap)break;
 }
 hooks.progress?.(1,count,'Complete');return {count,cancelled:false};
}

root.SWITZPainter={palette,adjusted,field,paint,planStroke,autoStyle};if(typeof module!=='undefined')module.exports=root.SWITZPainter;
})(typeof globalThis!=='undefined'?globalThis:this);
