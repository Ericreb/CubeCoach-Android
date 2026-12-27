package dev.cubecoach.vision;

import java.util.Arrays;

/**
 * A second opinion for *display only*. Fit two sticker lattices to a
 * shared straight ridge. Unlike the state reader, no complete face is
 * required. Missing corners, fingers and several undecodable stickers
 * are expected. Never pass this estimate to the move verifier or scanner.
 */
final class Ridge {
    final long time;
    // Ordered center colors. edge gives the visible neighboring edge
    // on the main face, 0..3 clockwise beginning at its top.
    final int front,side,edge;
    final float roll,tilt,cx,cy,span;
    private Ridge(Search s,long now){
        time=now;
        front=s.front;side=s.side;edge=s.edge;
        roll=s.roll;tilt=s.tilt;cx=s.cx;cy=s.cy;span=s.span;
    }

    private static final ThreadLocal<Search> CACHE=new ThreadLocal<Search>(){
        @Override protected Search initialValue(){return new Search();}
    };
    static Ridge read(Scan s,int[] pixels,long now){
        if(s==null||s.n!=3||pixels==null||s.w<120||s.h<120||s.w>320||s.h>320||
            pixels.length<s.w*s.h)return null;
        Search a=CACHE.get();
        a.p=pixels;a.w=s.w;a.h=s.h;a.limit=Math.min(s.w,s.h);
        try{return a.find(now);}
        finally{a.p=null;}
    }

    // Soft-focus sticker boundaries and narrow, dark plastic seams.
    private static int diff(int a,int b){
        if(a==0||b==0)return 0;
        int m=Math.max(Math.abs((a&255)-(b&255)),Math.max(Math.abs((a>>8&255)-(b>>8&255)),
                Math.abs((a>>16&255)-(b>>16&255))));
        return Math.min(80,Math.max(0,m-14));
    }
    private static int ink(int p){
        int r=p>>16&255,g=p>>8&255,b=p&255;
        int m=Math.max(r,Math.max(g,b)),d=m-Math.min(r,Math.min(g,b));
        if(m<60)return -1;
        if(100*d<25*m&&m>108)return 0;
        if(100*d<50*m)return -1;
        if(m==r){
            int k=(g-b)*100;
            if(k>=-46*d&&k<=13*d&&g*100<r*35)return 1;
            if(k>=18*d&&k<=61*d&&b*100<r*30)return 4;
            return k>72*d?3:-1;
        }
        if(m==g){
            if((r-b)*100>=d*65)return 3;
            return (r-b)*100<=d*38&&(b-r)*100<=d*78?2:-1;
        }
        return (r-g)*100<=d*48?5:-1;
    }

    // Coordinates are relative to the preview center. The largest
    // permitted input is 320 square. Votes need ±200 bins; the cross-
    // lattice search extrapolates farther along the projected ridge.
    private static final int R=352,N=R*2+1,K=15,A=17;
    private static final float STEP=(float)Math.toRadians(3);
    private static final float[] SIN=new float[A],COS=new float[A];
    static {
        for(int i=0;i<A;i++){
            SIN[i]=(float)Math.sin((i-A/2)*STEP);
            COS[i]=(float)Math.cos((i-A/2)*STEP);
        }
    }
    private static final class Fit {
        int axis,k,fold,lo,hi,score;
    }
    private static final class Search {
        int[] p;
        int w,h,limit;
        int front,side,edge,n;
        float roll,tilt,cx,cy,span;
        float tx,ty;
        final int[][] histogram=new int[A][N];
        final int[] peaks=new int[24],sum=new int[N],near=new int[N];
        final Fit[] best=new Fit[K];
        final int[][] rows=new int[6][N];
        final int[] votes=new int[6];
        Search(){for(int i=0;i<K;i++)best[i]=new Fit();}
        private int at(float u,float v){
            int x=Math.round(w*.5f+u*tx+v*ty),y=Math.round(h*.5f+u*ty-v*tx);
            return x<0||x>=w||y<0||y>=h?0:p[y*w+x]|0xff000000;
        }
        Ridge find(long now){
            n=0;bestRating=0;
            for(int axis=0;axis<2;axis++)search(axis);
            for(int i=0;i<n;i++){
                // 6 rows × 4 edge samples × 80 points; each plane can
                // contribute at most 9 clean cells and 6 borders.
                if(best[i].score+6*4*80*4+2400<=bestRating)break;
                validate(best[i]);
            }
            return bestRating>0?new Ridge(this,now):null;
        }
        // Accumulate boundary votes for the two possible axes and all
        // small rolls. Use 3 px contrast; adjacent pixels in a video are
        // often nearly identical, even across a real seam.
        private void search(int d){
            tx=d==0?1:0;ty=d==0?0:1;
            for(int[] hist:histogram)Arrays.fill(hist,0);
            int range=(d==0?h:w)/2-2;
            for(int i=-11;i<=11;i++){
                int u=i*limit/48;
                int a=at(u,-range-1),b=at(u,-range),c=at(u,-range+1);
                for(int j=-range;j<=range;j++){
                    int next=at(u,j+2),m=diff(a,next);
                    a=b;b=c;c=next;if(m==0)continue;
                    for(int k=0;k<A;k++){
                        int t=(int)(R+.5f+u*SIN[k]+(j+.5f)*COS[k]);
                        histogram[k][t]+=m;
                    }
                }
            }
            for(int k=0;k<A;k++){
                int[] hist=histogram[k];
                for(int i=R-203;i<R+204;i++)
                    sum[i]=(hist[i-2]+hist[i-1]+hist[i]+hist[i+1]+hist[i+2])/3;
                int count=0;
                for(int i=R-200;i<R+201;i++){
                    near[i]=Math.max(Math.max(sum[i-2],sum[i+2]),Math.max(sum[i],Math.max(sum[i-1],sum[i+1])));
                    if(sum[i]<145||sum[i]<sum[i-1]||sum[i]<=sum[i+1]||sum[i]<sum[i-2]||sum[i]<sum[i+2])continue;
                    if(count>0&&i-peaks[count-1]<=5){
                        if(sum[i]>sum[peaks[count-1]])peaks[count-1]=i;
                    }else if(count==peaks.length){count=0;break;}
                    else peaks[count++]=i;
                }
                if(count<5)continue;
                for(int b=1;b<count-1;b++){
                    int mid=peaks[b],fold=mid-R;
                    if(Math.abs(fold)>limit*.36f||sum[mid]<620)continue;
                    for(int i=0;i<b;i++){
                        int lo=mid-peaks[i];
                        if(lo<limit*.12f)continue;
                        int s0=band(mid,-lo);
                        if(s0==0)continue;
                        for(int j=b+1;j<count;j++){
                            int hi=peaks[j]-mid;
                            if(hi<limit*.12f||Math.min(lo,hi)<Math.max(lo,hi)*.18f||
                                Math.abs(2*fold+hi-lo)>limit*.61f)continue;
                            int len=lo*lo+hi*hi;
                            if(len<limit*limit*.11f||len>limit*limit*.87f)continue;
                            int s1=band(mid,hi);
                            if(s1==0)continue;
                            int score=s0+s1+sum[mid]*3-Math.abs(fold)*16;
                            if(score>=8350)add(d,k,fold,lo,hi,score);
                        }
                    }
                }
            }
        }
        private int band(int b,int span){
            int a=b+Math.round(.382f*span),c=b+Math.round(.71f*span);
            int r=(int)(Math.abs(span)*.04f);
            int x=Math.max(near[a],Math.max(near[a-r],near[a+r]));
            int y=Math.max(near[c],Math.max(near[c-r],near[c+r]));
            if(Math.max(x,y)<360||Math.min(x,y)<95)return 0;
            return Math.min(1100,x)+Math.min(1100,y)+Math.min(1000,sum[b+span]);
        }
        private void add(int d,int k,int mid,int lo,int hi,int score){
            if(n==K&&score<=best[n-1].score)return;
            // Keep different folds, not fifteen roll variants of one.
            int ix=Math.min(n,K-1);
            for(int i=0;i<n;i++){
                Fit a=best[i];
                if(a.axis==d&&Math.abs(a.fold-mid)<6&&Math.abs(k-a.k)<=2&&
                   Math.abs(lo-a.lo)+Math.abs(hi-a.hi)<16){
                    if(a.score>=score)return;
                    ix=i;break;
                }
            }
            if(ix==n)n++;
            Fit a=best[ix];
            while(ix>0&&best[ix-1].score<score){best[ix]=best[ix-1];ix--;}
            best[ix]=a;
            a.axis=d;a.k=k;a.fold=mid;a.lo=lo;a.hi=hi;a.score=score;
        }

        int bestRating;
        // Check both outer boundaries, supporting internal column seams
        // and quiet sticker interiors. Reject a false fold through a real
        // 3x3 face when strong transitions cut across the proposed tiles.
        private int checkStrip(int u,int width,int start,int span,int first){
            int clean=0,dirty=0,borders=0,cross=0;
            float radius=Math.abs(span)*.06f;
            int offGrid=0;
            for(int i=0;i<3;i++){
                float t=(i+.5f)/3;
                float v=start+t*shrink[first+i]/shrink[first+2]*span;
                float cell=width*shrink[first+i]/3;
                int[] row=rows[first+i];
                int lk=0,rk=0,ik=0;
                for(int j=-3;j<=3;j++){
                    float off=cell*.05f*j;
                    lk=Math.max(lk,row[R+u+Math.round(off-1.5f*cell)]);
                    rk=Math.max(rk,row[R+u+Math.round(off+1.5f*cell)]);
                    ik=Math.max(ik,Math.max(row[R+u+Math.round(off-.5f*cell)],row[R+u+Math.round(off+.5f*cell)]));
                }
                if(ik>30)cross++;
                if(lk>=38)borders++;
                if(rk>=38)borders++;
                for(int j=-1;j<=1;j++){
                    float x=u+j*cell;
                    int a=at(x,v);
                    int noisy=0;
                    for(int k=-1;k<=1;k++)for(int l=-1;l<=1;l++){
                        int b=at(x+k*cell*.19f,v+l*radius);
                        if(b==0||diff(a,b)>26)noisy++;
                    }
                    if(noisy<=1&&ink(a)>=0)clean++;
                    if(noisy>=3)dirty++;
                    for(int k=-1;k<=1;k++){
                        float xx=x+cell*.15f*k;
                        int prior=at(xx,v-radius);
                        for(int b=1;b<=5;b++){
                            int next=at(xx,v-radius+b*radius*.4f);
                            if(diff(prior,next)>40){offGrid++;break;}
                            prior=next;
                        }
                    }
                }
            }
            return offGrid<=5&&clean>=5&&dirty<=3&&cross>=2&&borders>=2?clean*100-dirty*110+borders*50:0;
        }

        private int center(float u,float v,float du,float dv){
            Arrays.fill(votes,0);
            for(int i=-2;i<=2;i++)for(int j=-2;j<=2;j++){
                int color=ink(at(u+i*du,v+j*dv));
                if(color>=0)votes[color]++;
            }
            for(int i=0;i<6;i++)if(votes[i]>=19)return i;
            return -1;
        }
        final float[] shrink=new float[6];
        // For each sticker row, measure transverse contrast along a ray.
        // The two planar grids must share the same extrapolated endpoints
        // at the fold. A single square or a colored wall is insufficient.
        private void validate(Fit a){
            tx=a.axis==0?COS[a.k]:-SIN[a.k];ty=a.axis==0?SIN[a.k]:COS[a.k];
            float len=(float)Math.hypot(a.lo,a.hi);
            int bound=Math.min(R-5,(int)(len*1.18f));
            float focus=limit*1.5f;
            for(int i=0;i<6;i++){
                int d=i<3?-a.lo:a.hi,other=i<3?a.hi:a.lo;
                float t=(i%3+.5f)/3,ratio=1+other*1.2f/focus;
                float dist=t*ratio/(1+(ratio-1)*t);
                float v=a.fold+d*dist;
                shrink[i]=1/(1+t*(ratio-1));
                int[] row=rows[i];
                int prev=at(-bound-1,v),last=at(-bound,v),cur=at(-bound+1,v);
                for(int j=-bound;j<=bound;j++){
                    int next=at(j+2,v);
                    sum[j+R]=diff(prev,next);prev=last;last=cur;cur=next;
                }
                for(int j=R-bound+2;j<=R+bound-2;j++)
                    row[j]=Math.max(Math.max(sum[j-2],sum[j+2]),Math.max(Math.max(sum[j-1],sum[j+1]),sum[j]));
            }
            int rating=0,axisU=0,width=0;
            int min=(int)(len*.96f),max=(int)(len*1.57f);
            int step=Math.max(2,(int)(len*.022f));
            int radius=Math.round(.23f*len);
            for(int half=min/2;half<max/2;half+=step){
                for(int u=-radius;u<=radius;u+=step){
                    int score=0,x=0,y=0,seams=0;
                    for(int i=0;i<6;i++){
                        float halfRow=half*shrink[i];
                        int[] row=rows[i];
                        int left=row[R+u-Math.round(halfRow)];
                        int right=row[R+u+Math.round(halfRow)];
                        int l=row[R+u-Math.round(halfRow/3)];
                        int r=row[R+u+Math.round(halfRow/3)];
                        if(l+r>=34)seams++;
                        if(Math.max(left,right)>32&&l+r>=30){
                            if(i<3)x++;else y++;
                        }
                        score+=left+right+l+r;
                    }
                    if(score>rating&&seams>=4&&x>=2&&y>=2){
                        rating=score;axisU=u;width=2*half;
                    }
                }
            }
            // In orthographic projection the two depths are sine and
            // cosine legs. Allow for perspective enlargement at the fold
            // but reject long thin grids that do not fit a cube.
            if(rating<750||width<Math.max(82,len*1.02f)||width>len*(1.26f+len*.65f/focus))return;
            int low=center(axisU,a.fold-.55f*a.lo,width*.037f,a.lo*.038f);
            int high=center(axisU,a.fold+.55f*a.hi,width*.037f,a.hi*.038f);
            if(low<0||high<0||low%3==high%3)return;
            int c0=checkStrip(axisU,width,a.fold,-a.lo,0);
            if(c0==0)return;
            int c1=checkStrip(axisU,width,a.fold,a.hi,3);
            if(c1==0)return;
            int score=a.score+rating*4+c0+c1;
            if(score<=bestRating||score<13600||c0+c1<1150)return;
            bestRating=score;
            boolean flip=a.hi>a.lo;
            front=flip?high:low;side=flip?low:high;edge=flip?a.axis+2:a.axis;
            roll=(a.k-A/2)*STEP;
            int main=flip?a.hi:a.lo,other=flip?a.lo:a.hi;
            float near=main*(1+1.2f*other/focus),far=other*(1+1.2f*main/focus);
            float angle=(float)(Math.atan2(far,near)+Math.atan((flip?-a.fold:a.fold)/focus));
            tilt=Math.max(.1f,Math.min(1.25f,angle));
            float v=a.fold+(flip?.55f:-.55f)*main;
            cx=w*.5f+tx*axisU+ty*v;cy=h*.5f+ty*axisU-tx*v;
            span=(width+main)*.5f;
        }
    }
}
