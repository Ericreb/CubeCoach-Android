package dev.cubecoach.vision;

/** Display only. No path to the solver, the move voter, or the step index.
 * A missing instruction and a missing camera stream have different clocks. */
final class PracticeHints {
    static final int NORMAL=0, FRAME=1, UNCOVER=2, SQUARE=3, NEIGHBOR=4,
            HOLD=5, CHECK=6, RETRY=7, PAUSED=8;
    static final long STALL_MS=1200, STREAM_MS=1600;
    private long noCue=-1,cueSince=-1,lastFrame=-1;
    private int half=-1,kind;
    private Sight step;
    private boolean dark;
    private long dimSince=-1,missingSince=-1;
    private int adjustment;

    void reset(){
        noCue=cueSince=lastFrame=dimSince=missingSince=-1;
        kind=adjustment=NORMAL;half=-1;step=null;dark=false;
    }
    void start(long now){lastFrame=now;}
    long streamDelay(long now){
        return lastFrame<0?STREAM_MS:Math.max(0,STREAM_MS-(now-lastFrame));
    }
    int current(long now){return streamDelay(now)==0?PAUSED:kind;}

    // Keep the observed 90-degree intermediate in the thumbnail only.
    // The actionable correction is always taken from a fresh FIX frame.
    byte[] preview(Sight b,byte[] state,boolean accepted){
        if(b!=step){step=b;half=-1;}
        if(b==null)return state;
        if(accepted){half=-1;return b.tracker.after[b.move];}
        if(b.other!=half||b.phase==Sight.CONFLICT)half=-1;
        if(b.phase==Sight.FIX&&b.other>=0){
            if(b.n==3&&b.move%3==1&&b.move/3==b.other/3&&b.other%3!=1&&
                    b.cue>=0&&b.cue<15)half=b.other;
            return b.tracker.after[b.other];
        }
        return half>=0&&b.phase==Sight.VERIFY?b.tracker.after[half]:state;
    }
    boolean midway(){return half>=0;}

    // Sample only the central area. Insufficient light may suggest a lamp,
    // never a color or a turn. Ignore an invalid or missing frame buffer.
    private static boolean dim(Scan s,int[] pixels){
        if(pixels==null||s.w<16||s.h<16||pixels.length<s.w*s.h)return false;
        int bright=0;
        for(int i=2;i<8;i++)for(int j=2;j<8;j++){
            int p=pixels[(s.h*i/10)*s.w+s.w*j/10];
            if(Math.max((p>>16)&255,Math.max((p>>8)&255,p&255))>=75)bright++;
        }
        return bright<=3;
    }
    void frame(Follow f,Scan s,int[] pixels,Guidance guide,boolean layer,
               boolean midpoint,long now){
        if(lastFrame>=0&&(now<=lastFrame||now-lastFrame>=STREAM_MS)){
            noCue=cueSince=dimSince=missingSince=-1;dark=false;adjustment=NORMAL;
        }
        lastFrame=now;
        // Even a latched blue request needs a usable picture. Do not keep
        // asking for another 90 degrees once the cube has left the frame.
        if(s.seen<=s.n*s.n/2&&dim(s,pixels)){
            if(dimSince<0)dimSince=now;
        }else dimSince=-1;
        dark=dimSince>=0&&now-dimSince>=600;
        boolean missing=!s.located&&!s.oblique&&f.flank==null;
        if(missing||dark){
            if(missingSince<0)missingSince=dark?dimSince:now;
        }else missingSince=-1;
        boolean action=layer||midpoint||guide.phase==Guidance.SWITCH||
                guide.center>=0||guide.indistinguishable;
        kind=NORMAL;
        if(!layer&&!midpoint&&missingSince>=0&&now-missingSince>=STALL_MS&&
                (action||dark||s.seen==0)){
            kind=FRAME;return;
        }
        if(action){
            // A single-frame flicker must not buy another full wait.
            if(cueSince<0)cueSince=now;
            if(now-cueSince>=200){noCue=-1;adjustment=NORMAL;}
            return;
        }
        cueSince=-1;
        if(noCue<0)noCue=now;
        long elapsed=now-noCue;
        // Keep the fast verification hint for a potentially ambiguous F.
        boolean front=guide.offered&&s.n==3&&f.heldGrip>=0&&
            f.base.move/3==f.heldGrip/4&&s.located&&!s.oblique&&s.cells[4]==f.heldGrip/4;
        if(elapsed<(front?700:STALL_MS))return;
        if(f.frontPending()||f.movement==Motion.MOVING||f.movement==Motion.REVERSE||
                f.movement==Motion.ROLLED){kind=HOLD;return;}
        if(dark){kind=FRAME;return;}
        if(f.base.phase==Sight.CONFLICT&&elapsed>=4500){kind=RETRY;return;}
        // Avoid alternating instructions when corner visibility flickers.
        if(elapsed<2800){
            if(adjustment==NORMAL){
                if(missing)adjustment=FRAME;
                else if(s.oblique||f.flank!=null||!s.aligned)adjustment=SQUARE;
                else if(f.partial.masked||s.seen<s.n*s.n||s.quality<s.n*s.n)adjustment=UNCOVER;
                else adjustment=guide.offered?CHECK:NEIGHBOR;
            }
            kind=adjustment;return;
        }
        kind=guide.offered?CHECK:NEIGHBOR;
    }
    String title(int k){
        switch(k){
            case FRAME:return dark?"光线偏暗，请补光":"让魔方回到画面中央";
            case UNCOVER:return "移开手指，露出四角";
            case SQUARE:return "把一面正对镜头";
            case HOLD:return "各层对齐后，停稳一下";
            case NEIGHBOR:return "整颗换面，让相邻面朝前";
            case CHECK:return "整颗换到相邻面核对";
            case RETRY:return "图案仍与记录不符";
            case PAUSED:return "相机画面未更新";
            default:throw new IllegalArgumentException();
        }
    }
    String detail(int k,boolean offered){
        switch(k){
            case PAUSED:return "先别拧层 · 切到后台再回来";
            case CHECK:return "别重复拧 · 整颗换面不计步";
            case NEIGHBOR:return "握住所有层一起转 · 换面不计步";
            case RETRY:return "先别拧层 · 换面仍不符可重新录入";
            case FRAME:return dark?"让一面完整入镜 · 先别拧层":"露出整面 · 光线暗时请补光";
            default:return offered?"正在核对 · 别重复拧":"保持各层不动，露出整个面";
        }
    }
}
