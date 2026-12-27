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
    // Only *settled, explainable* images can accumulate evidence that a
    // different view is needed. An interruption never spends this budget.
    private int proofKey=-1;
    private long firstProof,lastProof;
    private int proofFrames;
    private void breakProof(){proofKey=-1;proofFrames=0;}
    private boolean sustained(Scan s,long now){
        int key=0;
        for(byte cell:s.cells)key=key*6+cell;
        if(key!=proofKey||now<=lastProof||now-lastProof>260){
            firstProof=now;proofKey=key;proofFrames=0;
        }
        lastProof=now;
        return ++proofFrames>=3&&now-firstProof>=(offered?550:320);
    }
    private boolean blind;
    private boolean verify,hiddenLayer;
    boolean checkingTurn(){return verify;}
    String reason(){
        if(verify)return "核对上一步";
        if(hiddenLayer)return "看清背层";
        return blind?"看清转动的行列":"辨认朝向";
    }
    boolean waitingForGrid,indistinguishable;
    private void clear(){
        phase=NONE;
        edge=center=source=sourceGrip=-1;
        breakProof();
        blind=verify=hiddenLayer=waitingForGrid=indistinguishable=false;
    }
    private int rearGrip=-1,rearFrames;
    private long rearStart,rearLast,lostSince=-1;
    void reset(){clear();offered=false;anchor=-1;rearGrip=-1;rearFrames=0;}

    // A confirmed face identifies the back layer of the NEXT step even
    // before its first frame arrives. Never inherit a turn, a vote or a
    // remembered display pose. A blue request does not arm the tracker.
    void handoff(Sight next,int measuredGrip){
        if(next==null||next.n!=3||measuredGrip<0||measuredGrip>=24||offered||
                Grip.local(measuredGrip,next.move)<15)return;
        request(next,measuredGrip,measuredGrip/4,next.move/3,false,true);
        hiddenLayer=true;
    }

    // A rear twist leaves the front unchanged. PartialGuide rightly
    // refuses to treat this as a BEFORE or AFTER. For a view request only,
    // the visible stickers can still identify the orientation of this face.
    private int rearPose(Follow f,Scan s){
        Sight b=f.base;
        if(offered||b.n!=3||b.other>=0||b.phase==Sight.CONFLICT||!s.located||
                !s.aligned||s.oblique||s.evidence<60||f.flank!=null||
                f.movement==Motion.MOVING||f.movement==Motion.ROLLED)return -1;
        byte[] grid=f.partial.masked?f.partial.cells:s.cells;
        int face=(b.move/3+3)%6;
        if(grid[4]!=face||s.cells[4]!=face||Witness.seen(grid)<7)return -1;
        int match=-1;
        for(int g=4*face;g<4*face+4;g++){
            int errors=0;
            for(int i=0;i<9;i++)if(grid[i]>=0){
                if(s.cells[i]>=0&&grid[i]!=s.cells[i])return -1;
                if(grid[i]!=b.tracker.state[Witness.index(g,i)])errors++;
            }
            if(errors==1||errors==0&&match>=0)return -1;
            if(errors==0)match=g;
        }
        return match;
    }
    private void checkRear(Follow f,Scan s,long now){
        int g=rearPose(f,s);
        if(g<0||g!=rearGrip||now<=rearLast||now-rearLast>240){
            rearStart=now;rearFrames=0;rearGrip=g;
        }
        rearLast=now;
        if(g<0)return;
        // A roll can keep the center color but change where the named
        // neighbor is. Retire that direction until the new roll settles.
        if(hiddenLayer&&sourceGrip!=g)edge=-1;
        if(++rearFrames>=4&&now-rearStart>=300&&(!hiddenLayer||sourceGrip!=g||edge<0))
            handoff(f.base,g);
    }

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
        lostSince=-1;
        source=front;
        sourceGrip=g;
        edge=side(b,g,axis,correction,offered&&!rear);
        center=b.n==3&&g>=0?Witness.neighbor(g,edge)/4:-1;
        phase=SWITCH;
        blind=rear;
        verify=offered&&!rear;
        breakProof();
    }
    private static int observed(Sight b,Scan s){
        if(!s.located||s.oblique||!s.aligned||s.quality!=b.n*b.n||s.seen!=s.quality)return -1;
        if(b.n==3)return s.cells[4];
        // A 2x2 has no center. Track whether this visible pattern changed
        // without pretending to know the physical face or its orientation.
        return 6+(((s.cells[0]*6+s.cells[1])*6+s.cells[2])*6+s.cells[3]);
    }
    // Rank edges over the possible grips. A view that separates a real
    // tie takes precedence over a generally informative pattern.
    private static int bestEdge(Sight b,int grips,int witnesses){
        int best=-1,score=-1;
        for(int e=0;e<4;e++){
            int total=0;
            for(int bits=grips;bits!=0;bits&=bits-1){
                int g=Integer.numberOfTrailingZeros(bits);
                int face=Witness.neighbor(g,e)/4;
                total+=b.score[face];
                if(witnesses>0&&(witnesses&(1<<face))!=0)total+=500;
            }
            if(total>score){score=total;best=e;}
        }
        return best;
    }
    // Called once per delivered camera frame, never from a timer or paint.
    // A projected continuation may only redisplay a previously shown step.
    int present(Follow f,Scan s,int cue,int g,boolean projected,boolean retained,long now){
        Sight b=f.base;
        if(projected&&(!offered||edge>=0||center>=0||cue>=15))cue=-1;
        boolean same=cue>=0&&cue<15&&g>=0&&b.other<0&&b.sameStrip(g/4);
        if(cue>=0&&cue<15&&g>=0&&!same){
            clear();
            if(!projected){
                offered=true;anchor=g;b.tracker.armed=true;
            }
            return cue;
        }
        if(!projected&&(same||cue>=15&&cue<18)&&g>=0){
            if(!blind||sourceGrip!=g||edge<0)request(b,g,b.n==3?g/4:observed(b,s),
                    Grip.world(g,cue/3),b.other>=0,true);
            hiddenLayer=cue>=15;
            phase=SWITCH;
            return -1;
        }
        if(retained&&offered&&!blind){clear();return -1;}

        int front=observed(b,s);
        // A new center invalidates the old screen direction immediately.
        // Keep a justified request over a brief loss of the original face.
        boolean changed=b.n==3?s.located&&!s.oblique&&s.cells[4]>=0&&s.cells[4]!=source:
                front>=0&&front!=source;
        if((edge>=0||center>=0)&&changed)clear();
        if(!offered&&b.n==3)checkRear(f,s,now);
        // After a prolonged loss the previous screen direction is unsafe:
        // the user may already have followed it. Keep the color destination
        // if known, otherwise allow the framing/recovery hints to take over.
        if(edge>=0){
            boolean visible=b.n==3?s.located&&!s.oblique&&s.cells[4]==source:front==source&&front>=0;
            if(visible)lostSince=-1;
            else if(lostSince<0)lostSince=now;
            else if(now-lostSince>=800){
                if(center>=0)edge=-1;
                else clear();
            }
        }
        if(edge>=0||center>=0){
            phase=edge>=0?SWITCH:NONE;
            return -1;
        }
        waitingForGrid=front<0;
        indistinguishable=false;
        if(!offered&&b.phase!=Sight.PIVOT&&b.phase!=Sight.VERIFY&&!f.orient&&!f.checking){
            phase=NONE;breakProof();return -1;
        }
        phase=WAIT;
        // Sight may be collecting votes after a gap, even when the grid
        // detector already calls the picture stable. Give it first refusal.
        // A changing exposure can make raw RGB unstable even when Sight
        // has settled on the identical nine labels for the expected F end.
        // This can invite another view. It can never confirm a move.
        boolean frontPattern=offered&&b.n==3&&anchor>=0&&anchor/4==b.move/3&&
                front==anchor/4&&b.other<0&&b.settled&&!s.solid&&s.evidence>=75&&
                Grip.matches(3,b.tracker.after[b.move],s.cells)==(1<<anchor);
        if(front<0||(!s.stable&&!frontPattern)||!b.settled||f.frontPending()||f.flank!=null||
                f.partial.masked||f.movement==Motion.MOVING){
            breakProof();return -1;
        }
        int before=Grip.matches(b.n,b.tracker.state,s.cells);
        int after=offered?Grip.matches(b.n,b.tracker.after[b.move],s.cells):0;
        // A misread sticker can describe no legal view. Another viewpoint
        // cannot validate a nonexistent state. Wait for a fresh reading.
        if(before==0&&after==0&&(!offered||b.tracker.choices==0)){
            waitingForGrid=true;
            breakProof();return -1;
        }
        // For a visible move with a unique initial grip, the original
        // picture alone is positive evidence for staying on this face.
        if(offered&&b.other<0&&after==0&&anchor>=0&&before==(1<<anchor)){
            breakProof();return -1;
        }
        if(!sustained(s,now))return -1;
        int pose=Grip.single(before|after);
        int axis=b.other>=0?b.other/3:b.move/3;
        if(b.other>=0)pose=Grip.single(Grip.matches(b.n,b.tracker.after[b.other],s.cells));
        int witnesses=offered&&after!=0&&b.other<0?b.witnessFaces():-1;
        if(witnesses==0&&b.n==2&&b.phase==Sight.VERIFY&&b.tracker.armed){
            // Some pocket-cube patterns have exactly the same six single
            // views for both directions. Do not cycle through them forever.
            indistinguishable=true;
            return -1;
        }
        if(b.n==3&&pose<0&&front%3!=axis%3){
            // Different rolls can imply different physical directions.
            // Name a useful center instead of inventing a left/right arrow.
            int goal=b.goal>=0&&b.goal!=front?b.goal:b.fallback();
            if(goal<0||goal==front){
                for(int i=0;i<6;i++)if(i!=front&&i%3!=axis%3&&
                        (goal<0||goal==front||b.score[i]>b.score[goal]))goal=i;
            }
            if(goal>=0&&goal!=front){
                phase=NONE;source=front;center=goal;verify=offered;
                breakProof();
            }
            return -1;
        }
        // A front turn and a whole-cube roll can look alike. All four
        // directions show an adjacent strip. Rank them assuming the intended
        // turn for convenience only; never predict or count a center.
        int planningPose=pose<0?Grip.single(after):pose;
        request(b,planningPose,front,axis,b.other>=0,false);
        if(pose<0)center=-1;
        if(witnesses>0){
            int candidate=bestEdge(b,after,witnesses);
            if(b.n==3&&pose>=0){
                int neighbor=Witness.neighbor(pose,candidate)/4;
                if((witnesses&(1<<neighbor))==0){
                    // No adjacent face can decide it. One named destination
                    // is clearer than two successive 90-degree instructions.
                    edge=-1;phase=NONE;center=Integer.numberOfTrailingZeros(witnesses);
                    return -1;
                }
                center=neighbor;
            }
            edge=candidate;
        }else if(b.n==2&&planningPose<0)edge=bestEdge(b,after!=0?after:before,-1);
        return -1;
    }
}
