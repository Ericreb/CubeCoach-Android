package dev.cubecoach.vision;

import static dev.cubecoach.vision.Sight.*;

/** A single practice step, retaining the physical grip across short tracking
 * losses. Sight owns the exact face matcher. Flank and the native two-plane
 * detector can supply extra measured stickers when one face is ambiguous.
 * Only a stable, discriminating measurement commits the requested turn.
 */
final class Follow {
    final Sight base;
    private final Witness witness=new Witness();
    private final Motion motion=new Motion();
    int edge=-1, glimpse=-1, movement;
    boolean checking,more,orient;
    private int pending=-1, requested=-1, lastKey=-1, votes, lastSeen=-1;
    private long started,last,movingUntil,until;
    private boolean changed,fixIssued,anchored;
    Follow(Sight b){base=b;}
    void reset(){
        pending=requested=lastKey=lastSeen=edge=glimpse=-1;
        anchored=orient=fixIssued=checking=changed=false;votes=movement=0;movingUntil=until=0;
        motion.reset();base.resetVotes();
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
    // Share the same verification gate between native complete pairs and
    // shallow-tilt fits. Do not merge sticker samples from different times.
    private boolean pair(int result,int side,long now,boolean possible){
        base.interrupt();base.gap();
        int g=witness.pose;
        int key=(result+3)*128+4*g+side;
        if(votes==0||key!=lastKey||now<=last||now-last>480){
            lastKey=key;votes=0;started=now;
        }
        last=now;votes++;
        if(pending>=0)waitSide();
        if(votes<4||now-started<245)return false;
        if(result==base.move){
            base.phase=ACCEPT;base.pose=g;return true;
        }
        if(result<0){more=true;return false;}
        glimpse=side;base.pose=g;
        if(result==Witness.BEFORE){
            // A decisive observation of the unchanged cube cancels a suspected
            // turn. A view that is also the goal may not cancel the request.
            if(possible&&pending>=0){waitSide();more=true;return false;}
            base.other=-1;clear();lastSeen=g;until=now+1600;anchored=false;
        }else{
            base.other=result;checking=fixIssued=false;edge=-1;
            pending=g;requested=side;changed=true;
        }
        if(pending<0){
            base.phase=SEEK;base.goal=-1;base.cue=-1;
        }
        return false;
    }
    private boolean fits(byte[] grid,int pose,byte[] state){
        for(int k=0;k<9;k++)if(grid[k]>=0&&grid[k]!=state[Witness.index(pose,k)])return false;
        return true;
    }
    boolean frame(Scan s,int[] pixels,int top,long now){
        if(base.phase==ACCEPT)return false;
        if(base.n!=3)return base.frame(s,pixels,top,now);
        int event=motion.push(s,pixels,base.cue,now);
        if(event==Motion.MOVING||event==Motion.REVERSE||event==Motion.ROLLED){
            movingUntil=now+220;movement=event;
            if(pending>=0)changed=true;
        }else if(event==Motion.RETURNED){
            movement=event;movingUntil=now+450;changed=false;
        }else if(now>movingUntil)movement=Motion.IDLE;

        glimpse=-1;more=false;
        if(base.tracker.armed||orient){
            byte[] a=null,b=null;int side=-1;
            if(s.oblique&&s.edge>=0){
                a=s.cells;b=s.neighbor;side=s.edge;
            }else if(orient||pending>=0||!s.located||s.oblique||s.quality<9||base.phase==VERIFY){
                Flank f=Flank.read(s,pixels);
                if(f!=null){a=f.front;b=f.cells;side=f.edge;}
            }
            if(side>=0){
                int actual=witness.read(base,a,b,side);
                if(actual!=Witness.UNKNOWN&&(base.tracker.armed||actual==Witness.BEFORE)){
                    int g=witness.pose;
                    boolean possible=actual==Witness.BEFORE&&fits(a,g,base.tracker.after[base.move])&&
                        fits(b,Witness.neighbor(g,side),base.tracker.after[base.move]);
                    return pair(actual,side,now,possible);
                }
                // Don't reinterpret contradictory adjacent planes as a flat face.
                if(s.oblique||pending>=0){
                    votes=0;base.interrupt();base.gap();
                    if(pending>=0)waitSide();
                    return false;
                }
            }
        }
        votes=0;
        boolean ready=s.located&&!s.oblique&&s.aligned&&s.quality==9&&s.seen==9;
        if(pending>=0&&!ready)changed=true;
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
        if(base.frame(s,pixels,top,now))return true;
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
            if(g!=pending||changed){waitSide();return false;}
        }else clear();
        int best=Witness.edge(base,g);
        if(best>=0&&base.phase!=CONFLICT){
            cue(g,base.move,best);
        }
        return false;
    }
}
