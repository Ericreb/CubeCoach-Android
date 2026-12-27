package dev.cubecoach.vision;

/**
 * One presentation per solver step. A camera-relative B is a request for
 * another view. Its world move is never sent to the renderer or executed
 * here. Follow still evaluates all 18 alternatives, including an actual B.
 */
final class Guidance {
    static final int NONE=0, WAIT=1, SWITCH=2;
    int phase,edge=-1,center=-1;
    boolean offered;
    private int anchor=-1,source=-1,sourceGrip=-1;
    private long missing=-1,arrived=-1;
    private boolean blind;
    private void clear(){
        phase=NONE;
        edge=center=source=sourceGrip=-1;
        missing=arrived=-1;
        blind=false;
    }
    void reset(){clear();offered=false;anchor=-1;}

    // A matcher may arm itself on a BEFORE image even when its suggested
    // layer is hidden. A regrip alone must never enable accepting that step.
    boolean frame(Follow f,Scan s,int[] pixels,int top,long now){
        if(!offered)f.base.tracker.armed=false;
        boolean hit=f.frame(s,pixels,top,now);
        if(!offered){
            if(hit)f.reset();
            f.base.tracker.armed=false;
            return false;
        }
        return hit;
    }
    static int side(Sight b,int g,int axis,boolean correction,boolean checking){
        if(g<0)return 1;
        int best=-1,selected=1;
        for(int e=0;e<4;e++){
            int side=Witness.neighbor(g,e)/4;
            // Looking straight at the turning face or its opposite doesn't
            // show the changed row/column. Never ask for either as proof.
            if(side%3==axis%3)continue;
            int score=correction?0:b.score[side];
            int rank=(score>=140?600:score>=100?400:score>0?200:0)
                    +((e&1)==1?16:0)+(e==1?2:0)+score%10;
            if(!correction&&score>=140&&side==b.fallback())rank+=32;
            // When just checking the previous action, prefer a face that
            // leaves the NEXT action on a visible row/column too.
            if(checking&&b.following>=0&&b.following/3%3==side%3)rank-=65;
            if(rank>best){selected=e;best=rank;}
        }
        return selected;
    }
    private void request(Sight b,int g,int front,int axis,boolean correction,boolean rear){
        source=front;
        sourceGrip=g;
        edge=side(b,g,axis,correction,offered&&!rear);
        center=b.n==3&&g>=0?Witness.neighbor(g,edge)/4:-1;
        phase=SWITCH;
        blind=rear;
        arrived=-1;
    }
    private static int observed(Sight b,Scan s){
        if(!s.located||s.oblique||!s.aligned||s.quality!=b.n*b.n||s.seen!=s.quality)return -1;
        if(b.n==3)return s.cells[4];
        // A 2x2 has no center. Track whether this visible pattern changed
        // without pretending to know the physical face or its orientation.
        return 6+(((s.cells[0]*6+s.cells[1])*6+s.cells[2])*6+s.cells[3]);
    }
    // Called once per delivered camera frame, never from a timer or paint.
    // A projected continuation may only redisplay a previously shown step.
    int present(Follow f,Scan s,int cue,int g,boolean projected,boolean retained,long now){
        Sight b=f.base;
        if(projected&&(!offered||blind||cue>=15))cue=-1;
        boolean same=cue>=0&&cue<15&&g>=0&&b.other<0&&b.sameStrip(g/4);
        if(cue>=0&&cue<15&&g>=0&&!same){
            clear();
            if(!projected){
                offered=true;anchor=g;b.tracker.armed=true;
            }
            return cue;
        }
        if((same||cue>=15&&cue<18)&&g>=0){
            if(!blind||sourceGrip!=g)request(b,g,b.n==3?g/4:observed(b,s),
                    Grip.world(g,cue/3),b.other>=0,true);
            phase=SWITCH;
            arrived=-1;
            return -1;
        }
        if(retained&&offered&&!blind){clear();return -1;}

        int front=observed(b,s);
        if(edge>=0){
            // A named destination is a suggestion. The first verified
            // new grip wins, even if it came from the other direction.
            if(front>=0&&front!=source&&s.stable){
                if(arrived<0)arrived=now;
                phase=WAIT;
                if(now-arrived<1050)return -1;
                // Symmetric or indecisive landing. Do not keep directing
                // the old arrow around the cube. Give one usable center.
                if(b.n==2){
                    int next=Grip.single(Grip.matches(2,b.tracker.state,s.cells));
                    int lastEdge=edge;
                    request(b,next,front,b.move/3,false,false);
                    if(next<0)edge=(lastEdge&1)==1?0:1;
                    return -1;
                }
                phase=NONE;
                edge=-1;
                center=b.fallback()!=front?b.fallback():-1;
                source=front;blind=false;
                return -1;
            }
            if(front==source)arrived=-1;
            phase=arrived>=0?WAIT:SWITCH;
            return -1;
        }
        if(arrived>=0&&front==source)return -1;
        if(!offered&&b.phase!=Sight.PIVOT&&b.phase!=Sight.VERIFY&&!f.orient&&!f.checking){
            phase=NONE;return -1;
        }
        phase=WAIT;
        if(missing<0||now<missing)missing=now;
        // While a turn is in flight, an occlusion is normal. Allow the
        // exact and partial matchers to settle before requesting any move.
        if(f.frontPending()||now-missing<(offered?950:320))return -1;
        if(front<0||!s.stable){
            // A measured pair may finish the check during a natural turn.
            // Give it time. Never direct a regrip from a lost camera pose.
            if(now-missing>2100){phase=NONE;center=b.n==3?b.fallback():-1;}
            return -1;
        }
        int pose=Grip.single(Grip.matches(b.n,b.tracker.state,s.cells));
        if(offered){
            int after=Grip.single(Grip.matches(b.n,b.tracker.after[b.move],s.cells));
            if(after>=0)pose=after;
            // After a front twist vs a roll the same image can have two
            // different tops. Give a direction only, not a guessed color.
            if(anchor>=0&&anchor/4==front&&anchor!=pose&&front==b.move/3)pose=-1;
        }
        request(b,pose,front,b.move/3,false,false);
        return -1;
    }
}
