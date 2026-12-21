package studio.swz.draw;
import java.util.*;
final class Geometry {
    static final class P { final float x,y; P(float x,float y){this.x=x;this.y=y;} }
    static final class Job { final int w,h; final List<List<P>> paths; final List<Integer> colors; final List<String> palette; final double strokeWidth; Job(int w,int h,List<List<P>> p){this(w,h,p,Collections.emptyList(),Collections.emptyList(),1.2);} Job(int w,int h,List<List<P>> p,List<Integer> c,List<String> pal,double sw){this.w=w;this.h=h;paths=p;colors=c;palette=pal;strokeWidth=sw;} }
    static final class Box { final int l,t,r,b; Box(int l,int t,int r,int b){this.l=l;this.t=t;this.r=r;this.b=b;} }
    static double distance(P a,P b){return Math.hypot(a.x-b.x,a.y-b.y);}
    static List<List<P>> fit(Job j,Box b){
        double s=Math.min((b.r-b.l)/(double)j.w,(b.b-b.t)/(double)j.h);
        double x0=b.l+((b.r-b.l)-j.w*s)/2, y0=b.t+((b.b-b.t)-j.h*s)/2;
        List<List<P>> out=new ArrayList<>();
        for(List<P> path:j.paths){List<P> p=new ArrayList<>();for(P q:path){P n=new P((float)(x0+q.x*s),(float)(y0+q.y*s)); if(p.isEmpty()||distance(p.get(p.size()-1),n)>.05)p.add(n);} if(p.size()>1)out.add(p);}
        return out;
    }
    // Keep tiny source marks as real points, rather than silently dropping them.
    static List<P> mappedPath(Job j,List<P> source,Box b){
        double s=Math.min((b.r-b.l)/(double)j.w,(b.b-b.t)/(double)j.h);
        double x0=b.l+((b.r-b.l)-j.w*s)/2, y0=b.t+((b.b-b.t)-j.h*s)/2;
        List<P> mapped=new ArrayList<>();
        for(P q:source){
            P n=new P((float)(x0+q.x*s),(float)(y0+q.y*s));
            if(!Float.isFinite(n.x)||!Float.isFinite(n.y)||n.x<b.l||n.x>b.r||n.y<b.t||n.y>b.b)throw new IllegalArgumentException("Mapped path outside canvas");
            if(mapped.isEmpty()||distance(mapped.get(mapped.size()-1),n)>.05)mapped.add(n);
        }
        if(mapped.isEmpty())throw new IllegalArgumentException("Empty mapped path");
        if(mapped.size()==1)return Arrays.asList(mapped.get(0),mapped.get(0));
        List<P> out=simplify(mapped,.18);
        // RDP can collapse very small loops. Preserve their original geometry.
        return length(out)<.15?mapped:out;
    }
    static List<List<P>> testPaths(List<List<P>> paths,int count){
        List<List<P>> out=new ArrayList<>();
        List<List<P>> candidates=new ArrayList<>();for(List<P> q:paths)if(length(q)>=8)candidates.add(q);
        if(candidates.isEmpty())candidates.addAll(paths);
        int n=Math.min(count,candidates.size());for(int i=0;i<n;i++){int k=n==1?0:(int)((long)i*(candidates.size()-1)/(n-1));out.add(candidates.get(k));}
        return out;
    }
    static List<P> simplify(List<P> p,double tolerance){
        int n=p.size(); if(n<=2)return p; boolean[] keep=new boolean[n];keep[0]=keep[n-1]=true;ArrayDeque<int[]> stack=new ArrayDeque<>();stack.push(new int[]{0,n-1});
        while(!stack.isEmpty()){int[] z=stack.pop();P a=p.get(z[0]),b=p.get(z[1]);double dx=b.x-a.x,dy=b.y-a.y,den=dx*dx+dy*dy,best=tolerance*tolerance;int k=-1;
            for(int i=z[0]+1;i<z[1];i++){P q=p.get(i);double t=den==0?0:Math.max(0,Math.min(1,((q.x-a.x)*dx+(q.y-a.y)*dy)/den));double ex=q.x-a.x-t*dx,ey=q.y-a.y-t*dy,v=ex*ex+ey*ey;if(v>best){best=v;k=i;}}
            if(k>=0){keep[k]=true;stack.push(new int[]{z[0],k});stack.push(new int[]{k,z[1]});}}
        List<P> r=new ArrayList<>();for(int i=0;i<n;i++)if(keep[i])r.add(p.get(i));return r;
    }
    static List<List<P>> optimize(List<List<P>> in){ // Preserve original stroke order and corners.
        List<List<P>> out=new ArrayList<>();for(List<P> p:in){List<P> q=simplify(p,.45);if(q.size()>1&&length(q)>.1)out.add(q);}return out;
    }
    static double length(List<P> p){double s=0;for(int i=1;i<p.size();i++)s+=distance(p.get(i-1),p.get(i));return s;}
    static long duration(List<P> p,double length,double pxPerMs){
        // Allow extra samples on tight turns; the platform resamples gestures.
        int turns=0; for(int i=1;i<p.size()-1;i++){P a=p.get(i-1),b=p.get(i),c=p.get(i+1);double d=distance(a,b)*distance(b,c);if(d>0&&((b.x-a.x)*(c.x-b.x)+(b.y-a.y)*(c.y-b.y))/d<.65)turns++;}
        double v=Math.min(pxPerMs,turns>0?1.15:2.6); if(length<35)v=Math.min(v,.65); return Math.max(length<35?140:110,Math.max(Math.round(length/v),55L*(turns+1)));
    }
}
