package dev.cubecoach.vision;

/**
 * Display decisions only. No predicted center, timeout or animation is
 * ever supplied to the image matcher. Keep one physical action on screen.
 */
final class Guidance {
    static final String[] EDGE={"上边","右边","下边","左边"};
    static final String[] FACE={"上面","右侧","下面","左侧"};
    static final int NONE=0, WAIT=1, TILT=2, PAIR=3;
    int phase,edge=-1,center=-1;
    long since;
    private int reference=-1;
    private String caption="";
    private long last;
    void reset(){
        phase=NONE;reference=edge=center=-1;
        since=last=0;
    }

    // Show a neighbor color only for a known physical grip. During a roll
    // the front grid alone does not tell us which way the body is facing.
    void update(boolean needsCheck,boolean paired,boolean findingGrip,boolean pending,
                int side,int grip,int observedCenter,long now){
        if(!needsCheck){reset();return;}
        if(paired){
            phase=PAIR;edge=center=reference=-1;last=now;return;
        }
        if(side<0||side>3||(!findingGrip&&grip>=0&&observedCenter>=0&&grip/4!=observedCenter)){
            reset();return;
        }
        int anchor=findingGrip?-1:grip;
        if(edge!=side||reference!=anchor||now<last||now-last>600){
            since=now;reference=anchor;edge=side;
            center=reference<0?-1:Witness.neighbor(reference,side)/4;
            caption="露出"+FACE[edge]+(center<0?"中心":Puzzle.COLORS[center]+"色中心");
        }
        last=now;
        phase=pending||(!findingGrip&&now-since<330)?WAIT:TILT;
    }
    String reveal(){return phase==TILT?caption:"";}
    String tip(){return EDGE[edge]+"靠近镜头";}
    // A rear turn made without touching the visible face can leave every
    // front pixel unchanged. Only the footer may change on this timer.
    static final class RearReminder {
        private int key=-1;
        private long start,last;
        private String line;
        String update(int move,int side,long now){
            if(move<15||move>17||side<0||side>3){
                key=-1;
                return "";
            }
            int next=4*move+side;
            if(key!=next||now<last||now-last>700){
                key=next;start=now;
                line="已拧好？别再拧 · 让"+EDGE[side]+"靠近镜头";
            }
            last=now;
            return now-start<2400?"金色弧线指背层 · 看上方分层演示":line;
        }
    }
    static String rear(int move){
        switch(move%3){
            case 0:return "背层上沿向左推 90°";
            case 1:return "背层转半圈 180°";
            default:return "背层上沿向右推 90°";
        }
    }
    static String hold(int n,int move){
        return (n==3?"固定前两层":"固定前一层")+
            (move%3==1?" · 往哪边拧都行":" · 按屏幕方向推");
    }
}
