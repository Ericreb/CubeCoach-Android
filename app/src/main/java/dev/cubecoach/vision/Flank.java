package dev.cubecoach.vision;

import java.util.Arrays;

/**
 * Two adjoining 3x3 planes, from a thin side to an equal-width pair. A square finder can
 * snap to three rows crossing the fold or lose its entire fit here. Start
 * with the pixels again; the square's angle is only a search prior.
 * No reference stickers, move history or predicted colors enter this fit.
 */
final class Flank {
    final int edge,count;
    // Both grids in screen order after rotating their shared edge flat.
    // edge 0/1/2/3 = U/R/D/L; -1 means an unreadable sticker.
    final byte[] front,cells;
    // Screen-space quads in the corresponding grid's TL, TR, BR, BL order.
    // tilt is the main face's angle away from the camera, in radians.
    final float roll,tilt,cx,cy,span;
    final float[] quad=new float[8],sideQuad=new float[8];
    private Flank(Fit fit,Search s,byte[] main,byte[] neighbor,int n,
                  float height,float far,float end,float foldU,float farU,float endU){
        edge=fit.edge;front=main;cells=neighbor;count=n;roll=fit.angle;
        float width=fit.span,depth=fit.depth,v=fit.fold;
        // The ratio of projected width to far-edge height removes perspective.
        // Near the edge of the frame compensate for the viewing ray at the fold.
        tilt=(float)(Math.atan2(depth/end,width/far)+Math.atan(v/(s.limit*1.30)));
        float t=height/(height+far),midU=foldU+(farU-foldU)*t,midV=v-width*t;
        cx=s.w*.5f+midU*s.tx+midV*s.ty;
        cy=s.h*.5f+midU*s.ty-midV*s.tx;
        span=(width+(height+far)*.5f)*.5f;
        edge(s,quad,edge,foldU,v,height);
        edge(s,quad,edge+2,farU,v-width,-far);
        edge(s,sideQuad,edge,endU,v+depth,end);
        edge(s,sideQuad,edge+2,foldU,v,-height);
    }
    private static void edge(Search s,float[] points,int first,float center,float v,float length){
        for(int k=0;k<2;k++){
            int i=((first+k)&3)*2;
            float u=center+(k-.5f)*length;
            points[i]=s.w*.5f+u*s.tx+v*s.ty;
            points[i+1]=s.h*.5f+u*s.ty-v*s.tx;
        }
    }
    // Reuse the histograms on the camera thread, never the camera buffer.
    private static final ThreadLocal<Search> CACHE=new ThreadLocal<Search>(){
        @Override protected Search initialValue(){return new Search();}
    };
    static Flank read(Scan s,int[] pixels){return read(s,pixels,-1);}
    static Flank read(Scan s,int[] pixels,int side){return find(s,pixels,side,false);}
    static Flank readWide(Scan s,int[] pixels){return find(s,pixels,-1,true);}
    private static Flank find(Scan s,int[] pixels,int side,boolean wide){
        if(s==null||s.n!=3||pixels==null||side< -1||side>3||s.w<120||s.h<120||
                s.w>320||s.h>320||pixels.length<s.w*s.h)return null;
        Search q=CACHE.get();
        q.reset(s,pixels);q.wide=wide;
        try{return q.run(side);}
        finally{q.p=null;}
    }

    private static int diff(int a,int b){
        if(a==0||b==0)return 0;
        return Math.max(Math.abs((a&255)-(b&255)),Math.max(Math.abs((a>>8&255)-(b>>8&255)),
                Math.abs((a>>16&255)-(b>>16&255))));
    }
    // Use tighter intervals than capture, especially for ambiguities
    // between orange and red, low-saturation highlights and hands.
    private static int classify(int p){
        int r=p>>16&255,g=p>>8&255,b=p&255;
        int m=Math.max(r,Math.max(g,b)),d=m-Math.min(r,Math.min(g,b));
        if(m<65)return -1;
        if(d*100<=m*24&&m>=104)return 0;
        if(d*100<m*49)return -1;
        if(m==r){
            int t=(g-b)*100;
            if(t>=-d*47&&t<=d*10&&g*100<r*35)return 1;
            if(t>=d*19&&t<=d*62)return 4;
            return t>=d*77?3:-1;
        }
        if(m==g){
            if((r-b)*100>=d*65)return 3;
            if((r-b)*100<=d*38&&(b-r)*100<=d*78)return 2;
            return -1;
        }
        return (r-g)*100<=d*48?5:-1;
    }
    private static final int R=240,SIZE=R*2+1,BEAM=12,ANGLES=11;
    private static final float STEP=(float)Math.toRadians(3);
    private static final float[] COS=new float[ANGLES],SIN=new float[ANGLES];
    static{
        for(int k=0;k<ANGLES;k++){
            COS[k]=(float)Math.cos((k-ANGLES/2)*STEP);
            SIN[k]=(float)Math.sin((k-ANGLES/2)*STEP);
        }
    }
    private static final class Fit {
        float angle;
        int edge,fold,span,depth,score;
    }
    private static final class Search {
        int[] p;
        int w,h,limit;
        float roll;
        boolean wide;
        // u runs along the fold, v runs from the main face toward its neighbor.
        float tx,ty;
        final int[][] votes=new int[ANGLES][SIZE];
        final int[] peaks=new int[16],sum=new int[SIZE],counts=new int[6];
        final Fit[] best=new Fit[BEAM];
        int size;
        void reset(Scan s,int[] pixels){
            size=0;
            p=pixels;w=s.w;h=s.h;limit=Math.min(w,h);
            roll=s.located&&Math.abs(s.roll)<.83f?s.roll:0;
        }
        private void axis(float a){tx=(float)Math.cos(a);ty=(float)Math.sin(a);}
        private int at(float u,float v){
            int x=Math.round(w*.5f+u*tx+v*ty),y=Math.round(h*.5f+u*ty-v*tx);
            return x<0||x>=w||y<0||y>=h?0:p[y*w+x]|0xff000000;
        }
        Flank run(int side){
            for(int d=0;d<2;d++)if(side<0||(side&1)==d)search(d,side);
            for(int i=0;i<size;i++){
                Flank f=sample(best[i]);
                if(f!=null)return f;
            }
            return null;
        }
        private void search(int d,int side){
            // A sparse family of scan lines votes for parallel boundaries
            // in both directions at once. Correct for a small roll.
            for(int[] v:votes)Arrays.fill(v,0);
            axis(roll+d*1.5707963f);
            int span=Math.min(R-20,Math.max(w,h)*3/5);
            for(int j=-10;j<=10;j++){
                float u=j*limit/52f;
                int last=0;
                for(int v=-span;v<=span;v++){
                    int q=at(u,v),m=diff(last,q);last=q;
                    if(m<31)continue;
                    int weight=Math.min(m,100);
                    for(int k=0;k<ANGLES;k++){
                        int at=(int)(R+.5f+(v-.5f)*COS[k]+u*SIN[k]);
                        votes[k][at]+=weight;
                    }
                }
            }
            for(int k=0;k<ANGLES;k++){
                int[] hst=votes[k];
                int n=0;
                for(int i=2;i<SIZE-2;i++)
                    sum[i]=hst[i-2]+hst[i-1]+hst[i]+hst[i+1]+hst[i+2];
                for(int i=5;i<SIZE-5;i++){
                    int m=sum[i];
                    if(m<510||m<sum[i-1]||m<=sum[i+1])continue;
                    int t=0,div=0;
                    for(int j=i-2;j<=i+2;j++){t+=(j-i)*hst[j];div+=hst[j];}
                    int pos=i+Math.round((float)t/div);
                    if(n>0&&pos-peaks[n-1]<=3){
                        if(m>sum[peaks[n-1]])peaks[n-1]=pos;
                    }else if(n==peaks.length){n=0;break;}
                    else peaks[n++]=pos;
                }
                if(n<5)continue;
                float angle=roll+(k-ANGLES/2)*STEP;
                for(int sign=-1;sign<=1;sign+=2){
                    int e=d+(sign>0?0:2);
                    if(side>=0&&side!=e)continue;
                    for(int b=1;b<n-1;b++){
                        int fold=peaks[b];
                        if((fold-R)*sign< -limit*(wide?.20f:.10f)||sum[fold]<660)continue;
                        for(int a=b-sign;a>=0&&a<n;a-=sign){
                            int width=(fold-peaks[a])*sign;
                            if(width<limit*(wide?.25f:.31f)||width>limit*.89f)continue;
                            if(Math.abs((fold-R)*sign-width*.5f)>limit*.38f)continue;
                            int m1=peak(fold-sign*width*.37f,width*.05f);
                            int m2=peak(fold-sign*width*.71f,width*.05f);
                            if(Math.max(m1,m2)<680||Math.min(m1,m2)<245)continue;
                            for(int z=b+sign;z>=0&&z<n;z+=sign){
                                int depth=(peaks[z]-fold)*sign;
                                if(depth<Math.max(22,width*.16f)||depth>width*(wide?1.015f:.62f))continue;
                                int s1=peak(fold+sign*depth*.415f,depth*.065f);
                                int s2=peak(fold+sign*depth*.74f,depth*.055f);
                                if(Math.max(s1,s2)<605||Math.min(s1,s2)<185)continue;
                                int quality=strong(sum[peaks[a]])+strong(sum[fold])+strong(sum[peaks[z]])+
                                    strong(m1)+strong(m2)+strong(s1)+strong(s2);
                                if(quality<6650)continue;
                                keep(angle,e,sign*(fold-R),width,depth,quality);
                            }
                        }
                    }
                }
            }
        }
        int peak(float v,float radius){
            int pos=Math.round(v),r=Math.max(1,Math.round(radius));
            int high=0;
            for(int i=pos-r;i<=pos+r;i++)high=Math.max(high,sum[i]);
            return high;
        }
        int strong(int a){return Math.min(a,2200);}
        void keep(float angle,int e,int fold,int width,int depth,int q){
            if(size==BEAM&&best[size-1].score>=q)return;
            int pos=Math.min(size,BEAM-1);
            if(size<BEAM)size++;
            Fit f=best[pos];
            if(f==null)f=new Fit();
            while(pos>0&&best[pos-1].score<q){best[pos]=best[pos-1];pos--;}
            f.angle=angle;f.edge=e;f.fold=fold;f.span=width;f.depth=depth;f.score=q;
            best[pos]=f;
        }
        final int[] low=new int[5],high=new int[5];
        // Each strip should have three broad quiet patches with seams
        // in thirds, constrained by the projection of the adjacent strip.
        boolean line(float v,int col,float min,float max,int span){
            int n=0,last=0;
            int bound=Math.min(R-5,Math.max(w,h)*3/5);
            for(int i=-bound;i<=bound;i++){
                int a=at(i-1,v),b=at(i,v);
                if(diff(a,b)<32)continue;
                if(n>0&&i-last<=3)peaks[n-1]=i;
                else if(n==peaks.length)return false;
                else peaks[n++]=i;
                last=i;
            }
            float score=0;
            for(int a=0;a<n;a++)for(int b=a+2;b<n;b++){
                int l=peaks[a],r=peaks[b],len=r-l;
                if(len<min||len>max||Math.abs(l+r)>span*.70f)continue;
                float t=len/3f,err1=t,err2=t;
                for(int m=a+1;m<b;m++){
                    float off=peaks[m]-l;
                    err1=Math.min(err1,Math.abs(off-t));
                    err2=Math.min(err2,Math.abs(off-2*t));
                }
                float err=Math.min(err1,err2);
                if(err>t*.17f||b-a>5)continue;
                float rating=(err1+err2<t*.30f?2:1)-err/t-.35f*(b-a>3?1:0);
                if(rating>score){score=rating;low[col]=l;high[col]=r;}
            }
            return score>0;
        }
        private byte sticker(float u,float v,float du,float dv){
            Arrays.fill(counts,0);
            for(int i=-2;i<=2;i++)for(int j=-2;j<=2;j++){
                int c=classify(at(u+i*du,v+j*dv));if(c>=0)counts[c]++;
            }
            for(int c=0;c<6;c++)if(counts[c]>=22)return (byte)c;
            return -1;
        }
        // Seven presupposed boundaries alone are insufficient. A spurious
        // fit to a 4+2 grid is common at steep angles. Count observed seams
        // along the sticker centers and reject unexplained strong edges.
        boolean seams(float start,float span,float aspect,float center,float height){
            int good=0,bad=0;
            float margin=span<26?.22f:.265f;
            for(int j=-4;j<=4;j++){
                float u=center+j*height*.084f;
                int last=at(u,start),miss=0,mask=0;
                int len=(int)Math.abs(span);
                for(int k=1;k<=len;k++){
                    float a=(float)k/len;
                    int next=at(u,start+span*a);
                    if(diff(last,next)>=35){
                        float t=a*aspect/(1-a+a*aspect)*3;
                        if(Math.abs(t-1)<margin)mask|=1;
                        else if(Math.abs(t-2)<margin)mask|=2;
                        else if(t>margin&&t<3-margin)miss++;
                    }
                    last=next;
                }
                if(mask!=0)good++;
                if(mask==3)good++;
                if(miss>0)bad++;
            }
            return good>=8&&bad<4;
        }
        Flank sample(Fit f){
            axis(f.angle+f.edge*1.5707963f);
            float w=f.span,depth=f.depth,start=f.fold;
            if(!line(start-w*.19f,0,w*.90f,w*(wide?2.08f:1.48f),f.span))return null;
            int near=high[0]-low[0];
            if(!line(start-w*.84f,2,near*.72f,near*1.04f,f.span))return null;
            if(!line(start+depth*.57f,4,near*.59f,near*.95f,f.span))return null;
            if(Math.abs(low[0]+high[0]-low[2]-high[2])>near*.17f||
               Math.abs(low[0]+high[0]-low[4]-high[4])>near*.22f)return null;
            float mainShrink=(high[2]-low[2])/(float)near;
            float height=near*(1+.29f*(1-mainShrink));
            float width=(high[2]-low[2])-.24f*(near-(high[2]-low[2]));
            float end=height+(high[4]-low[4]-height)/.58f;
            if(end<.52f*height||end>.90f*height)return null;
            float ratio=w/width,ratio2=depth/end;
            float orthogonal=ratio*ratio+ratio2*ratio2;
            if(orthogonal<.68f||orthogonal>1.40f)return null;
            float c0=(low[0]+high[0])*.5f,c2=(low[2]+high[2])*.5f,c4=(low[4]+high[4])*.5f;
            if(!seams(start,-w,width/height,c0,near)||
               !seams(start,depth,end/height,c4,high[4]-low[4]))return null;
            byte[] main=new byte[9],side=new byte[9];
            int n=0,m=0;
            for(int plane=0;plane<2;plane++){
                float other=plane==0?width:end;
                float span=plane==0?-w:depth;
                for(int row=0;row<3;row++){
                    float t=(row+.5f)/3f;
                    float a=t/(other/height+(1-other/height)*t);
                    float u0=plane==0?c0+(c2-c0)*(a-.19f)/.65f:c0+(c4-c0)*a/.58f;
                    float dv=span/3*other/height*.077f;
                    float du=(height+(other-height)*a)/3;
                    float v=start+a*span;
                    for(int j=0;j<3;j++){
                        int idx=LiveGeometry.screenIndex(3,(plane==0?row:2-row)*3+j,f.edge);
                        byte val=sticker(u0+(j-1)*du,v,du*.09f,dv);
                        if(plane==0){main[idx]=val;if(val>=0)n++;}
                        else {side[idx]=val;if(val>=0)m++;}
                    }
                }
            }
            if(n<8||m<7||main[4]<0||side[4]<0||main[4]%3==side[4]%3)return null;
            float foldU=c0-(c2-c0)*(.19f/.65f);
            return new Flank(f,this,main,side,m,height,width,end,foldU,
                c2+(c2-c0)*(.16f/.65f),foldU+(c4-foldU)/.57f);
        }
    }
}
