/* Monochrome plotter job. No fill, no colour/pressure claims. */
(function(root){'use strict';function generate(rgba,w,h,quality,style){
 const gray=new Uint8Array(w*h);for(let i=0;i<gray.length;i++)gray[i]=Math.round(.299*rgba[4*i]+.587*rgba[4*i+1]+.114*rgba[4*i+2]);
 const paths=[], maxSegments=48000;let total=0;
 function add(p){if(p.length<2||total+p.length-1>maxSegments)return;paths.push(p);total+=p.length-1;}
 // Diagonal tonal hatch: a sparse light pass, cross-hatch in shadow,
 // denser parallel strokes only in deep blacks. Clip strokes to tone regions.
 if(style!=='contours'){
  const gap=quality>=1024?3.1:quality>=768?3.8:quality>=512?5:7;
  const tiers=[{gap:gap*2.2,cut:182,angle:-.60},{gap:gap*1.3,cut:110,angle:.88},{gap:Math.max(1.8,gap*.7),cut:58,angle:-.60}];
  const d=Math.hypot(w,h),hatchBudget=18000;
  for(const t of tiers){const ux=Math.cos(t.angle),uy=Math.sin(t.angle),vx=-uy,vy=ux;let row=0;
   for(let off=-d;off<=d&&total<hatchBudget;off+=t.gap,row++){
    const jitter=.24*Math.sin(row*2.399),cx=w/2+vx*(off+jitter),cy=h/2+vy*(off+jitter);let start=null,last=null;
    function flush(){if(start&&last&&Math.hypot(last[0]-start[0],last[1]-start[1])>=2.2)add([start,last]);start=last=null;}
    for(let u=-d;u<=d;u+=1){let x=cx+ux*u,y=cy+uy*u;if(x<0||y<0||x>w-1||y>h-1){if(start)flush();continue;}let ix=Math.round(x),iy=Math.round(y),on=gray[iy*w+ix]<t.cut;if(on){let q=[Math.round(x*10)/10,Math.round(y*10)/10];if(!start)start=q;last=q;}else if(start)flush();}
    if(start)flush();
   }
  }
 }
 if(style!=='hatch'){
  let detail=quality>=896?188:quality>=640?174:155;
  const edge=SWZEngine.generate(gray,w,h,{mode:'edge',threshold:detail,minlength:quality>=768?2:4});
  // Long coherent contours before smaller accents. Keep points as returned by edge engine.
  edge.paths.sort((a,b)=>b.length-a.length);for(let p of edge.paths)add(p);
 }
 return {version:1,width:w,height:h,paths};
}root.SWITZTone={generate};})(globalThis);
