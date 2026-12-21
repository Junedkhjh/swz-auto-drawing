package studio.swz.draw;
final class BrushSample {
    interface Pixels { int get(int x,int y); }
    static int diff(int a,int b){return Math.max(Math.abs((a>>16&255)-(b>>16&255)),Math.max(Math.abs((a>>8&255)-(b>>8&255)),Math.abs((a&255)-(b&255))));}
    static int[] locate(int w,int h,int canvasBottom,Pixels p){
        // ibisPaint portrait layout: square active brush swatch near bottom centre.
        // Check a flat interior and surrounding toolbar, never search the canvas.
        if(w<200||h<400)return null;
        int x=w/2, r=Math.max(5,Math.round(w*.025f)), edge=Math.round(w*.048f);
        int bestY=-1,best=-1;
        for(int y=(int)(h*.895);y<=(int)(h*.938);y+=Math.max(1,w/350)){
            if(y-edge<=canvasBottom||y+edge>=h-2)continue;
            int c=p.get(x,y), flat=0;
            for(int dy=-r;dy<=r;dy+=r)for(int dx=-r;dx<=r;dx+=r)if(diff(c,p.get(x+dx,y+dy))<=10)flat++;
            if(flat!=9)continue;
            int l=p.get(x-edge,y),rr=p.get(x+edge,y),t=p.get(x,y-edge),b=p.get(x,y+edge);
            if(diff(l,rr)>25||diff(t,b)>25||diff(l,t)>28)continue;
            int contrast=Math.min(Math.min(diff(c,l),diff(c,rr)),Math.min(diff(c,t),diff(c,b)));
            if(contrast<24)continue;
            int score=contrast-Math.abs(y-Math.round(h*.918f))/2;
            if(score>best){best=score;bestY=y;}
        }
        return bestY<0?null:new int[]{x,bestY};
    }
}
