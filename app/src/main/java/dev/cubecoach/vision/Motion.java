package dev.cubecoach.vision;

/**
 * Short motion history between two clear views of a cube. No prediction here
 * authorizes a turn: the state verifier must still see the resulting stickers.
 * The camera buffer is reused, so retain only sparse traces and cell labels.
 */
final class Motion {
    static final int IDLE=0, MOVING=1, REVERSE=2, ROLLED=3, RETURNED=4, LOST=5;
    int direction; // relative to the cue, 0 when unknown
    private static final int SIZE=72,PAD=7,STRIDE=SIZE+2*PAD;
    private final int[] horizontal=new int[3*STRIDE],vertical=new int[3*STRIDE];
    private final int[] frame=new int[3*STRIDE];
    private final byte[] original=new byte[9];
    private int n,w,h,side,cue=-1;
    private float cx,cy,roll;
    private long start,last,lastGood;
    private float previousRoll,total;
    private int peak,count,sign;
    private boolean armed,rolling;

    // Projection of an initially flat sticker row as the layer turns. Tangent
    // coordinate is x*cos(a) + radius*sin(a), measured in units of one face.
    private static final int MAX=11;
    private static final int[][] PROJECTION=projection();
    private static int[][] projection(){
        int[][] map=new int[2*MAX+1][SIZE];
        for(int step=-MAX;step<=MAX;step++){
            double angle=Math.toRadians(step*5),c=Math.cos(angle),s=Math.sin(angle);
            for(int j=0;j<SIZE;j++)
                map[MAX+step][j]=(int)Math.round((j+.5-SIZE*.5)*c+SIZE*.5*(1+s)-.5);
        }
        return map;
    }
    void reset(){
        cue=-1;count=sign=peak=direction=0;last=lastGood=start=0;
        total=0;armed=false;
    }
    private int lost(){reset();return LOST;}
    private boolean clear(Scan s){
        return s.located&&!s.oblique&&s.aligned&&s.quality>=s.n*s.n-1&&
            s.side>=60&&s.side<=Math.min(s.w,s.h)&&Math.abs(s.roll)<=.8f;
    }
    private void remember(Scan s,int[] rgb,long now){
        n=s.n;w=s.w;h=s.h;side=s.side;
        cx=s.x+side*.5f;cy=s.y+side*.5f;
        previousRoll=roll=s.roll;
        System.arraycopy(s.cells,0,original,0,n*n);
        start=last=lastGood=now;
        count=sign=peak=direction=0;total=0;armed=true;
        trace(rgb,false,horizontal);trace(rgb,true,vertical);
    }
    // The three taps are within the central third of the same sticker.
    // Averaging them tolerates seams, isolated glints and mild perspective.
    private void trace(int[] rgb,boolean transposed,int[] out){
        float c=(float)Math.cos(roll),s=(float)Math.sin(roll);
        float ux=transposed?-s:c,uy=transposed?c:s;
        float vx=transposed?c:-s,vy=transposed?s:c;
        float cell=(float)side/n,step=(float)side/SIZE;
        int dx=Math.round(vx*cell*.16f),dy=Math.round(vy*cell*.16f),d=dy*w+dx;
        int mx=Math.abs(dx),my=Math.abs(dy);
        for(int row=0;row<n;row++){
            float a=(row+.5f-n*.5f)*cell,b=(.5f-PAD)*step-side*.5f;
            float x=cx+a*vx+b*ux,y=cy+a*vy+b*uy;
            for(int k=0;k<STRIDE;k++,x+=ux*step,y+=uy*step){
                int i=Math.round(x),j=Math.round(y),p=i+j*w;
                if(i<mx||i>=w-mx||j<my||j>=h-my){out[row*STRIDE+k]=-1;continue;}
                int u=rgb[p-d],v=rgb[p],z=rgb[p+d];
                int r=((u>>16&255)+(v>>16&255)+(z>>16&255))/3;
                int g=((u>>8&255)+(v>>8&255)+(z>>8&255))/3;
                int blue=((u&255)+(v&255)+(z&255))/3;
                out[row*STRIDE+k]=(r<<16)|(g<<8)|blue;
            }
        }
    }
    private static int diff(int a,int b){
        if(a<0||b<0)return 96;
        int r=Math.abs((a>>16)-(b>>16)),g=Math.abs((a>>8&255)-(b>>8&255));
        return Math.min(96,Math.max(0,Math.max(Math.abs((a&255)-(b&255)),Math.max(r,g))-12));
    }
    // Register the non-moving rows first. A pan common to every strip should
    // never count as evidence that just the outside layer is moving.
    private int shift(int[] base,int active){
        int best=Integer.MAX_VALUE,offset=0;
        for(int t=-PAD;t<=PAD;t++){
            int sum=0;
            for(int r=0;r<n;r++)if(r!=active){
                int k=r*STRIDE+PAD;
                for(int j=2;j<SIZE-2;j++)sum+=diff(base[k+j],frame[k+j+t]);
            }
            int value=sum/((n-1)*(SIZE-4));
            if(value<best||value==best&&Math.abs(t)<Math.abs(offset)){best=value;offset=t;}
        }
        return best<=17?offset:SIZE;
    }
    // Return the apparent motion in degrees, or a sentinel if texture,
    // overlap, agreement or the separation from the opposite motion is poor.
    private int strip(int[] rgb){
        int f=cue/3,active=f==0||f==4?0:n-1;
        boolean column=f==1||f==4;
        int[] base=column?vertical:horizontal;
        trace(rgb,column,frame);
        int t=shift(base,active);
        if(t==SIZE)return Integer.MIN_VALUE;
        int k=active*STRIDE+PAD;
        int best=1000,negative=1000,positive=1000,winner=0,still=1000;
        for(int a=-MAX;a<=MAX;a++){
            int[] map=PROJECTION[MAX+a];
            int error=0,used=0,change=0;
            for(int j=2;j<SIZE-2;j++){
                int x=map[j];
                if(x<2||x>=SIZE-2)continue;
                int observed=frame[k+t+x];
                error+=diff(base[k+j],observed);
                change+=diff(base[k+x],observed);
                used++;
            }
            if(used<SIZE*2/5)continue;
            int cost=error/used;
            if(a==0)still=cost;
            else if(cost+4>change/used)continue;
            // Conserve the original pose if there is no convincing change.
            cost+=Math.abs(a)/3;
            if(a<0)negative=Math.min(negative,cost);
            if(a>0)positive=Math.min(positive,cost);
            if(cost<best){best=cost;winner=a;}
        }
        if(still<10)return 0;
        if(best>20||still-best<8||Math.abs(positive-negative)<5||Math.abs(winner)<2)
            return Integer.MIN_VALUE;
        return winner*5*(f==0||f==1?-1:1);
    }
    private boolean same(Scan s){
        for(int i=0;i<n*n;i++)if(original[i]!=s.cells[i])return false;
        return true;
    }
    private int signal(float angle,boolean rotation,Scan s,int[] pixels,long now){
        int current=angle>0?1:-1;
        int amount=Math.round(Math.abs(angle));
        if(amount<=6){
            boolean returned=count>=2&&peak>=15&&clear(s)&&same(s);
            if((returned||amount==0&&Math.abs(total)<3)&&clear(s)&&same(s))remember(s,pixels,now);
            direction=0;
            return returned?RETURNED:IDLE;
        }
        if(rolling!=rotation){
            rolling=rotation;sign=count=peak=0;
        }
        // Near 90 degrees the entering face can look like the old one moving
        // the other way. Never reverse the estimate without a return to zero.
        if(sign!=current){
            if(count>=2&&peak>=15)return IDLE;
            count=peak=0;sign=current;
        }
        // Emit only on progress. A stationary end pose should immediately
        // give the state verifier the screen back.
        if(peak!=0&&amount<peak+4)return IDLE;
        count++;peak=amount;
        if(count<2||peak<15)return IDLE;
        direction=rotation&&cue/3!=2?0:cue%3==1?1:current*(cue%3==2?-1:1);
        return rotation?ROLLED:direction==1?MOVING:REVERSE;
    }
    // Call after Scan.push with the previous displayed local move, or -1 when
    // the arrow is temporarily hidden. Reset between solve steps and pauses.
    int push(Scan s,int[] pixels,int lastCue,long now){
        direction=0;
        if(s==null||pixels==null||(s.n!=2&&s.n!=3)||s.w<32||s.h<32||s.w>320||s.h>320||
                pixels.length<s.w*s.h||lastCue>=18)return lost();
        if(armed&&(now<=last||now-last>420||now-start>2900||
                n!=s.n||w!=s.w||h!=s.h))return lost();
        if(lastCue>=0&&cue>=0&&lastCue!=cue)reset();
        if(!armed||cue<0&&lastCue<0){
            if(clear(s))remember(s,pixels,now);
            else reset();
            cue=lastCue;
            return IDLE;
        }
        if(lastCue>=0)cue=lastCue;
        if(cue/3==5){reset();return IDLE;} // The rear layer has no visible strip.
        last=now;
        if(s.oblique)return lost();
        if(clear(s)&&(Math.abs(cx-s.x-s.side*.5f)>side*.16f||
            Math.abs(cy-s.y-s.side*.5f)>side*.16f||Math.abs(s.side-side)>side*.19f||
            n==3&&original[4]>=0&&s.cells[4]>=0&&s.cells[4]!=original[4]))return lost();
        if(clear(s)){
            // Native roll is quantized to 6 degrees and wraps at +/-45.
            // Nearest-quarter unwrapping is meaningful only for modest steps.
            float delta=(float)Math.toDegrees(s.roll-previousRoll);
            delta-=90*Math.round(delta/90);
            if(Math.abs(delta)>38)return lost();
            previousRoll=s.roll;total+=delta;
        }
        boolean rotate=cue/3==2||Math.abs(total)>=11;
        if(rotate){
            if(!clear(s))return now-lastGood>180?lost():IDLE;
            lastGood=now;
            return signal(total,true,s,pixels,now);
        }
        int estimate=strip(pixels);
        if(estimate==Integer.MIN_VALUE){
            if(now-lastGood>250)return lost();
            return IDLE;
        }
        lastGood=now;
        return signal(estimate,false,s,pixels,now);
    }
}
