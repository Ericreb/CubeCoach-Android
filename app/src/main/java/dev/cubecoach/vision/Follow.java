package dev.cubecoach.vision;

import static dev.cubecoach.vision.Sight.*;

/** A single practice step, retaining the physical grip across short tracking
 * losses. Sight owns the exact face matcher. Flank and the native two-plane
 * detector can supply extra measured stickers when one face is ambiguous.
 * Only a stable, discriminating measurement commits the requested turn.
 */
final class Follow {
    final Sight base;
    final PartialGuide partial=new PartialGuide();
    private final Witness witness=new Witness();
    private final Motion motion=new Motion();
    final FrontTurn front=new FrontTurn();
    private final FrontHold still=new FrontHold();
    int edge=-1, glimpse=-1, movement;
    boolean checking,more,orient;
    // Raw geometry comes from flank, or the native Scan when flank is null.
    // pairGrip and pairEdge are the display convention AFTER applying swapped.
    Flank flank;
    int pairGrip=-1,pairEdge=-1,pairResult=Witness.UNKNOWN,anchorGrip=-1,votes;
    boolean swapped;
    private int pending=-1, requested=-1, lastKey=-1, lastSeen=-1;
    private long started,last,movingUntil,until;
    private static final int PAIR_GAP_MS=140;
    private int measuredA,measuredB,measuredResult;
    private long pausedAt=-1;
    private boolean changed,fixIssued,anchored;

    // A fading cue is a display aid only. It never arms the matcher, supplies
    // a pose, or stands in for a sticker sample. A follow owns exactly one step.
    private static final int HOLD_MS=450;
    int heldCue=-1,heldGrip=-1,heldEdge=-1;
    long holdUntil;
    boolean verifying;
    private int issued=-1;
    private long lastView;
    private boolean uncertain,fromFlat;
    private float lastRoll,lastX,lastY,lastSize;
    Follow(Sight b){base=b;}
    boolean frontPending(){return issued>=0&&front.pending();}
    void reset(){
        pending=requested=lastKey=lastSeen=edge=glimpse=-1;
        anchored=orient=fixIssued=checking=changed=false;votes=movement=0;movingUntil=until=0;
        clearPair();anchorGrip=-1;pausedAt=-1;
        heldCue=heldGrip=heldEdge=issued=-1;
        holdUntil=lastView=0;verifying=uncertain=false;
        motion.reset();base.resetVotes();partial.reset();front.reset();still.reset();
    }
    private void clearPair(){
        flank=null;pairGrip=pairEdge=-1;pairResult=Witness.UNKNOWN;swapped=false;
    }
    private void clear(){
        pending=requested=-1;
        orient=fixIssued=checking=changed=false;edge=-1;
    }
    private void waitSide(){
        checking=true;edge=requested;
        base.phase=VERIFY;base.cue=-1;base.goal=base.fallback();
        base.pose=pending;
    }
    private void cue(int g,int m,int side){
        pending=g;edge=requested=side;
        base.phase=base.other<0?GUIDE:FIX;
        base.goal=-1;base.cue=Grip.local(g,m);base.pose=g;
        base.tracker.armed=true;
        checking=false;changed=false;fixIssued=base.other>=0;orient=false;
    }
    private int correction(int actual){
        int m=base.move;
        return actual/3==m/3?3*(m/3)+(m-actual+4)%4-1:Puzzle.inverse(actual);
    }
    // Keep the on-screen reference face through the crossover. This affects
    // presentation only: a vote is always based on both measured grids.
    private void displayPair(int g,int side,float tilt){
        int h=Witness.neighbor(g,side);
        if(anchorGrip>=0&&anchorGrip/4==h/4)
            swapped=tilt<=0||tilt>=.63f; // keep until nearer than ~36°
        else if(anchorGrip>=0&&anchorGrip/4==g/4)
            swapped=tilt>.94f; // change at ~54°
        else swapped=tilt>.7853982f;
        pairGrip=swapped?h:g;
        pairEdge=swapped?side^2:side;
        anchorGrip=pairGrip;
    }

    // At the edge of the second-plane detector's range, a frame can lose
    // the side while the visible grid is still an exact match. Pause the
    // previous run only for one of those same two faces at the SAME roll.
    // This frame contributes neither votes nor elapsed time to a pair.
    private void pausePair(Scan s,long now){
        if(votes==0)return;
        byte[] cells=partial.masked?partial.cells:s.cells;
        boolean usable=partial.masked?partial.visible>=7:s.quality==9&&s.seen==9;
        int g=cells[4]==measuredA/4?measuredA:cells[4]==measuredB/4?measuredB:-1;
        if(!usable||!s.located||s.oblique||!s.aligned||g<0||now<=last||
           now-last>PAIR_GAP_MS||base.other>=0||
           measuredResult!=Witness.BEFORE&&measuredResult!=base.move||
           !fits(cells,g,measuredResult==Witness.BEFORE?base.tracker.state:base.tracker.after[base.move])){
            votes=0;
            return;
        }
        if(pausedAt<0)pausedAt=now;
    }

    // Share the same verification gate between native complete pairs and
    // shallow-tilt fits. Do not merge sticker samples from different times.
    private boolean pair(byte[] a,byte[] b,int side,float tilt,long now){
        partial.reset();base.interrupt();base.gap();
        int result=pairResult=witness.read(base,a,b,side);
        front.bridge(base,witness.pose,side,result,now);
        if(result==Witness.UNKNOWN||!base.tracker.armed&&result!=Witness.BEFORE){
            // A new observation must first establish the expected BEFORE
            // state. Never reinterpret contradictory planes as a flat face.
            votes=0;
            if(pending>=0)waitSide();
            return false;
        }
        int raw=witness.pose;
        displayPair(raw,side,tilt);
        int key=(result+3)*128+Witness.pairKey(raw,side);
        if(votes==0||key!=lastKey||now<=last||now-last>480||
                pausedAt>=0&&(now<=pausedAt||now-last>PAIR_GAP_MS)){
            lastKey=key;votes=0;started=now;
        }else if(pausedAt>=0)started+=now-pausedAt;
        pausedAt=-1;
        measuredA=raw;measuredB=Witness.neighbor(raw,side);measuredResult=result;
        last=now;votes=Math.min(votes+1,1000);
        if(pending>=0)waitSide();
        base.pose=pairGrip;
        if(votes<4||now-started<245)return false;
        if(result==base.move){
            base.phase=ACCEPT;return true;
        }
        if(result<0){more=true;return false;}
        int g=pairGrip;
        boolean before=result==Witness.BEFORE;
        if(before){
            // Even a crisp two-face image can hide a turn. Never reissue a
            // pending instruction if the same picture fits its target, or
            // if a previously detected mistake might still be present.
            int h=Witness.neighbor(raw,side);
            if(matchesPair(a,raw,b,h,base.move)||
                    base.other>=0&&matchesPair(a,raw,b,h,base.other)){
                if(pending>=0){waitSide();more=true;}
                else {base.phase=PIVOT;base.goal=base.fallback();}
                return false;
            }
            base.other=-1;
            lastSeen=g;until=now+1600;anchored=false;
        }else{
            base.other=result;
        }
        // This view already establishes both centers and the roll. Issue a
        // grip-relative instruction here, without asking for a flat regrip.
        // Retain the fallback edge in case only one face remains visible.
        int best=Witness.edge(base,g);
        cue(g,before?base.move:correction(result),best>=0?best:pairEdge);
        edge=-1;
        if(!before)glimpse=pairEdge;
        return false;
    }
    private boolean matchesPair(byte[] a,int g,byte[] b,int h,int move){
        byte[] target=base.tracker.after[move];
        return fits(a,g,target)&&fits(b,h,target);
    }
    private boolean fits(byte[] grid,int pose,byte[] state){
        for(int k=0;k<9;k++)if(grid[k]>=0&&grid[k]!=state[Witness.index(pose,k)])return false;
        return true;
    }
    private void remember(Scan s,long now){
        issued=base.cue;heldGrip=base.pose;heldEdge=edge;
        lastView=now;holdUntil=now+HOLD_MS;
        fromFlat=pairGrip<0;
        lastSize=s.side;lastX=s.x+s.side*.5f;lastY=s.y+s.side*.5f;lastRoll=s.roll;
        uncertain=false;
        still.lock(base,s,partial,heldGrip,now);
    }
    private boolean departed(Scan s,long now){
        if(now<lastView||now-lastView>HOLD_MS)return true;
        if(s.oblique||flank!=null){
            // Naming the other face first is fine when the shared edge
            // still pins the same grip. A non-trivial turn must be checked.
            return pairResult!=Witness.BEFORE||pairGrip!=heldGrip;
        }
        if(!s.located)return false;
        if(fromFlat&&lastSize>0&&s.side>0&&
             (Math.abs(s.x+s.side*.5f-lastX)>lastSize*.19f||
              Math.abs(s.y+s.side*.5f-lastY)>lastSize*.19f||
              Math.abs(s.side-lastSize)>lastSize*.22f))return true;
        if(fromFlat&&Math.abs(s.roll-lastRoll)>.31f)return true;
        byte[] present=partial.masked?partial.cells:s.cells;
        if(base.n==3&&present[4]>=0&&present[4]!=heldGrip/4)return true;
        int area=base.n*base.n,errors=0;
        for(int i=0;i<area;i++){
            int k=LiveGeometry.screenIndex(base.n,i,heldGrip);
            if(present[k]>=0&&present[k]!=base.tracker.state[area*(heldGrip/4)+i])errors++;
        }
        // One imperfectly classified sticker under a finger is common.
        // A fully resolved changed view, even a one-cell change, takes priority.
        if(partial.masked)return errors!=0;
        if(errors>=2||errors!=0&&s.quality==area&&s.aligned)return true;
        if(errors==0&&s.quality==area&&s.aligned)lastView=now;
        return false;
    }
    boolean frame(Scan s,int[] pixels,int top,long now){
        heldCue=-1;verifying=false;
        boolean accepted=match(s,pixels,top,now);
        if(accepted||base.phase==ACCEPT||base.other>=0){
            issued=-1;
            return accepted;
        }
        if(issued>=0&&departed(s,now))uncertain=true;
        // A short out-and-back tilt can make a camera-relative F look
        // ambiguous even though we still see the original nine stickers.
        if(still.same(this,s,top,now)&&(uncertain||checking)&&issued>=6&&issued<=8){
            cue(heldGrip,base.move,Witness.edge(base,heldGrip));
            remember(s,now);
            return false;
        }
        if(base.cue>=0&&base.phase==GUIDE){
            // F2 -> B2 -> U2 can describe ONE world move. After possible
            // motion, re-issuing from a different flat view is safe only
            // if this image rules out the intended result at EVERY roll.
            // A settled measured BEFORE pair already performed that test.
            if(base.n==3&&issued>=0&&!partial.active&&pairResult!=Witness.BEFORE&&
                    (uncertain||heldGrip!=base.pose)&&
                    Grip.matches(3,base.tracker.after[base.move],s.cells)!=0){
                uncertain=true;
                base.cue=-1;base.phase=VERIFY;base.goal=base.fallback();
                checking=true;
            }else{
                remember(s,now);
                return false;
            }
        }
        if(issued<0)return false;
        if(!uncertain&&now<holdUntil&&base.phase!=CONFLICT){
            heldCue=issued;
            return false;
        }
        verifying=true;
        if(base.goal<0)base.goal=base.fallback();
        // The old screen edge becomes meaningless once a different center
        // is visible. Ask for a named witness, not a stale direction.
        if(base.n==3&&s.located&&s.cells[4]>=0&&pending>=0&&s.cells[4]!=pending/4)
            edge=-1;
        return false;
    }
    private boolean match(Scan s,int[] pixels,int top,long now){
        if(base.phase==ACCEPT)return false;
        if(base.n!=3)return base.frame(s,pixels,top,now);
        int event=motion.push(s,pixels,base.cue,now);
        if(event==Motion.MOVING||event==Motion.REVERSE||event==Motion.ROLLED){
            movingUntil=now+220;movement=event;
            if(pending>=0)changed=true;
            if(issued>=0)uncertain=true;
        }else if(event==Motion.RETURNED){
            movement=event;movingUntil=now+450;changed=false;
        }else if(now>movingUntil)movement=Motion.IDLE;

        glimpse=-1;more=false;
        clearPair();
        if(s.oblique&&s.edge>=0)
            return pair(s.cells,s.neighbor,s.edge,s.tilt,now);
        // A strong frontal fit can still have a usable second plane. The
        // camera thread has already searched this frame and cached the fit.
        flank=s.wide(pixels);
        if(flank!=null)return pair(flank.front,flank.cells,flank.edge,flank.tilt,now);
        boolean ready=s.located&&!s.oblique&&s.aligned&&s.quality==9&&s.seen==9;
        // A short loss of one label is not evidence of movement. Real
        // changes and longer interruptions are checked in frame().
        if(pending>=0&&!ready&&(issued<0||now-lastView>HOLD_MS))changed=true;
        // A side can orient a symmetric face. Preserve that reference while
        // the same grid stays in view, not past a roll or a break in tracking.
        if(lastSeen>=0){
            boolean same=ready&&s.cells[4]==lastSeen/4&&fits(s.cells,lastSeen,base.tracker.state);
            if(now>=until||event==Motion.ROLLED||anchored&&!same)lastSeen=-1;
            else if(same){
                top=Grip.world(lastSeen,0);
                anchored=true;until=now+500;
            }
        }
        // Never feed a previous display pose back in as a new observation.
        base.pose=-1;
        int result=PartialGuide.NONE;
        if(base.other>=0||pixels==null)partial.reset();
        else result=partial.update(base,s,pixels,now);
        pausePair(s,now);
        int turn=front.update(base,s,pixels,partial,issued,heldGrip,top,now);
        if(turn>=0){
            clear();anchorGrip=turn;partial.active=false;
            base.partial(turn,true);
            return true;
        }
        // The full-color voter may keep counting real clear frames during a
        // handoff, but may not turn a masked sample into a completed move.
        // Partial frames break consecutive full votes, and vice versa for
        // a geometrically incompatible image.
        if(partial.masked){
            base.interrupt();base.gap();
        }else if(base.frame(s,pixels,top,now)){
            partial.active=false;return true;
        }
        if(result!=PartialGuide.NONE&&base.other<0&&base.cue<0){
            clear();anchorGrip=partial.grip;
            base.partial(partial.grip,result==PartialGuide.AFTER);
            return result==PartialGuide.AFTER;
        }
        partial.active=false;
        int g=base.pose;
        if(ready&&s.stable&&g<0&&pending<0&&base.other<0&&base.phase==PIVOT&&
                Integer.bitCount(Grip.matches(3,base.tracker.state,s.cells))>1){
            // A pure or symmetric face may be missing only its orientation.
            // First acquire a side WITHOUT authorizing a turn.
            orient=true;edge=1;
        }
        if(ready&&g<0&&base.other>=0&&base.settled)
            g=Grip.single(Grip.matches(3,base.tracker.after[base.other],s.cells));
        if(!ready||g<0){
            if(pending>=0){
                // Keep the same instruction through a camera gap or roll.
                // A known alternate turn is shown only with fresh evidence.
                if(base.other<0||fixIssued)waitSide();
                else {edge=-1;checking=false;}
            }
            return false;
        }
        anchorGrip=g;
        if(orient)clear();
        if(base.other>=0){
            int fix=correction(base.other);
            int matches=Grip.matches(3,base.tracker.after[base.other],s.cells);
            if(matches!=0){
                if(base.cue>=0){clear();return false;}
                int actual=Grip.single(matches);
                if(fixIssued&&pending>=0&&s.cells[4]==pending/4&&(changed||pending!=actual)){
                    waitSide();return false;
                }
                if(actual>=0){
                    int e=Witness.edge(base,actual);
                    if(e>=0)cue(actual,fix,e);
                }
            }
            return false;
        }
        if(base.cue>=0){
            clear();return false;
        }
        if(!base.tracker.unchanged||!base.tracker.armed)return false;
        if(pending>=0&&g/4==pending/4){
            // A gap alone must not strand a previously offered strip. Only
            // restore it from a fresh, unique BEFORE that excludes every
            // orientation of the intended outcome. A roll stays ambiguous.
            boolean original=g==pending&&base.settled&&
                    Grip.matches(3,base.tracker.state,s.cells)==(1<<g)&&
                    Grip.matches(3,base.tracker.after[base.move],s.cells)==0;
            if(g!=pending||changed&&!original){waitSide();return false;}
        }else clear();
        int best=Witness.edge(base,g);
        if(best>=0&&base.phase!=CONFLICT){
            cue(g,base.move,best);
        }
        return false;
    }
}
