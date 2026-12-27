package dev.cubecoach.vision;

import java.util.Arrays;

import static dev.cubecoach.vision.Grip.Tracker.*;

/**
 * A turn is teachable from a viewpoint only if its result can be observed.
 * Simulate the complete set of single-turn outcomes in every possible grip
 * BEFORE showing a cue. Confirmation still requires actual camera evidence.
 * No Activity, camera, wall clock or solution search dependency.
 */
final class Sight {
    static final int SEEK=0, PIVOT=1, GUIDE=2, VERIFY=3, FIX=4, CONFLICT=5, ACCEPT=6;
    final Grip.Tracker tracker;
    final int n,move;
    final int[] score=new int[6];
    int phase=SEEK,goal=-1,pose=-1,cue=-1,other=-1;
    private int preferred;
    int following=-1;
    private final int highest;
    private final byte[] sample,second=new byte[9];
    private int edge=-1;
    private final int paired;
    private final SolidCapture junction=new SolidCapture();
    private long first,last,ambiguousAt;
    private int votes,ambiguousMask,ambiguousFace=-1;
    private boolean slanted,waiting;
    boolean settled;
    private int lastCueFace=-1;

    Sight(int n,byte[] state,int move){
        this(n,state,move,-1);
    }
    Sight(int n,byte[] state,int move,int lastMove){
        tracker=new Grip.Tracker(n,state,move);this.n=n;this.move=move;
        // Opposite half turns commute. In this exact endgame a 180° roll
        // interchanges the two strips. On every adjacent view, taking either
        // one first leaves the other strip as the sole remaining action.
        int pair=0;
        if(n==3&&move%3==1&&lastMove==(move+9)%18){
            byte[] end=tracker.after[move].clone();Puzzle.turn(n,end,lastMove);
            if(Puzzle.complete(n,end))pair=mask(move)|mask(lastMove);
        }
        paired=pair;
        sample=new byte[n*n];
        int best=-1,max=0;
        for(int f=0;f<6;f++){
            score[f]=rate(f);
            if(score[f]>max){max=score[f];best=f;}
        }
        preferred=best;highest=max;
    }
    // At a necessary regrip prefer a center that stays useful for a run of
    // subsequent turns. Keep any safe grip already chosen by the user.
    static Sight start(int n,byte[] cube,int[] path,int index){
        Sight first=new Sight(n,cube,path[index],index+2==path.length?path[index+1]:-1);
        if(index+1<path.length)first.following=path[index+1];
        if(n!=3||first.highest<140)return first;
        first.preferred=Comfort.prefer(cube,path,index,first.preferred);
        return first;
    }
    int fallback(){return preferred;}
    // A visible strip can be physically moving yet have identical colors at
    // both ends (common near a half-turn finish). If a more useful view
    // exists, get that grip before asking the user to turn this layer.
    boolean sameStrip(int face){
        if(n!=3||face<0||face>=6||face%3==move/3%3||score[face]!=0||highest==0)return false;
        for(int k=face*9;k<face*9+9;k++)
            if(tracker.state[k]!=tracker.after[move][k])return false;
        return true;
    }
    // A side reading interrupts consecutive front samples, not the pending step.
    void interrupt(){votes=0;clearTies();tracker.forget();}
    private byte[] face(byte[] s,int f){
        return Arrays.copyOfRange(s,f*n*n,(f+1)*n*n);
    }
    private int mask(int m){return 1<<(n==2?m%9:m);}
    // No camera pose should be able to explain the new grid as an old one.
    // Prefer several changed stickers. A front turn is indistinguishable
    // from rolling the entire cube when only its front grid is visible.
    private int rate(int f){
        if(f%3==move/3%3)return 0;
        byte[] cur=face(tracker.state,f),end=face(tracker.after[move],f);
        if(Grip.matches(n,tracker.state,end)!=0)return 0;
        int poses=Grip.matches(n,tracker.state,cur);
        boolean unique=Grip.single(poses)>=0;
        if(!unique&&n==2){
            unique=true;
            for(int g=0;g<24;g++)if((poses&(1<<g))!=0&&Grip.local(g,move)%9!=Grip.local(f*4,move)%9)
                unique=false;
        }
        int changes=0;
        for(int i=0;i<cur.length;i++)if(cur[i]!=end[i])changes++;
        return (unique?100:0)+(tracker.candidates(end)==mask(move)?40:0)+changes;
    }
    // Some symmetric patterns need a second view. Use a different center
    // which splits the tied outcomes instead of asking for any other face.
    private int probe(int from,int options){
        int pick=-1,best=-1;
        for(int f=0;f<6;f++)if(f!=from&&score[f]>0){
            int pts=score[f];
            if(options!=0){
                byte[] end=face(tracker.after[move],f);
                int tied=tracker.candidates(end)&options;
                pts+=200*(18-Integer.bitCount(tied));
            }
            if(pts>best){best=pts;pick=f;}
        }
        return pick<0?preferred:pick;
    }
    // Only rank a new viewpoint. No predicted color enters the matcher.
    // Even a face that would be useless alone can split a known tie.
    int witnessFaces(){
        int expected=mask(move);
        if((ambiguousMask&expected)==0||ambiguousMask==expected)return -1;
        int useful=0;
        for(int f=0;f<6;f++){
            int options=tracker.candidates(face(tracker.after[move],f));
            if((options&ambiguousMask)==expected)useful|=1<<f;
        }
        return useful;
    }
    void resetVotes(){
        first=last=0;votes=0;cue=-1;pose=-1;
        ambiguousMask=0;ambiguousFace=-1;
        tracker.forget();
    }
    private void seek(boolean check,int f){
        cue=-1;goal=f;phase=check?VERIFY:PIVOT;
    }
    void gap(){
        // Invalidate the decision immediately. Follow may briefly retain
        // its *display* without treating that as fresh evidence.
        cue=-1;pose=-1;
        if(phase==GUIDE||phase==FIX){
            waiting=true;
            seek(true,lastCueFace);
        }else if(phase==CONFLICT)seek(true,preferred);
    }
    boolean frame(Scan s,int[] pixels,int top,long now){
        settled=false;
        // Follow changes in classified stickers, not exact RGB values.
        // An intermittent missed grid must not restart a confirmed request.
        boolean skew=s.oblique;
        boolean fallback=s.solid&&n==3&&s.quality==9&&pixels!=null&&
            Grip.matches(3,tracker.after[move],s.cells)!=0&&junction.structured(s,pixels);
        boolean ok=fallback||s.quality==n*n&&s.seen==n*n&&
            (skew?!s.solid:s.located&&s.aligned&&(!s.solid||s.solidGrid));
        if(!ok){
            gap();
            if(phase==SEEK&&n==3&&preferred>=0&&s.solid&&s.stable)seek(false,preferred);
            return false;
        }
        if(votes==0||now-last>480||now<=last||skew!=slanted||!Arrays.equals(sample,s.cells)||
                edge!=s.edge||(s.edge>=0&&!Arrays.equals(second,s.neighbor))){
            gap();first=now;votes=0;slanted=skew;
            System.arraycopy(s.cells,0,sample,0,s.cells.length);
            edge=s.edge;
            if(edge>=0)System.arraycopy(s.neighbor,0,second,0,9);
        }
        last=now;votes=Math.min(1000,votes+1);
        boolean weak=!skew&&!s.solid&&s.weakGrid&&s.evidence<75;
        int millis=s.solid?500:weak?490:skew?330:265;
        if(votes<(weak||s.solid?6:4)||now-first<millis)return false;
        settled=!skew;
        if(skew&&edge>=0)return pair(sample,second,edge);
        return read(sample,top,skew,now);
    }
    // Two grids share an edge in screen coordinates. Require both colors,
    // their adjacency AND their relative roll under a single physical grip.
    static int joint(byte[] state,byte[] main,byte[] side,int edge){
        int a=Grip.matches(3,state,main),b=Grip.matches(3,state,side),bits=0;
        for(int g=0;g<24;g++)if((a&(1<<g))!=0){
            int f=Grip.world(g,edge<2?edge:edge+1);
            int neighbor=4*f+ScanPose.predict(g/4,g&3,f);
            if((b&(1<<neighbor))!=0)bits|=1<<g;
        }
        return bits;
    }
    static byte[] distinguish(FaceAlignment pending,byte[] a,byte[] b,int side){
        if(pending==null||side<0||side>3)return null;
        byte[] result=null;
        for(java.util.List<byte[]> list:Arrays.asList(pending.legal,pending.twisted))
            for(byte[] candidate:list)if(joint(candidate,a,b,side)!=0){
                if(result!=null)return null;
                result=candidate;
            }
        return result;
    }
    boolean pair(byte[] a,byte[] b,int side){
        cue=-1;pose=-1;
        if(phase==ACCEPT||n!=3||!tracker.armed)return false;
        if(joint(tracker.state,a,b,side)==0){
            int bits=0;
            for(int i=0;i<18;i++)if(joint(tracker.after[i],a,b,side)!=0)bits|=mask(i);
            if(bits==mask(move)){
                pose=Grip.single(joint(tracker.after[move],a,b,side));
                phase=ACCEPT;return true;
            }
        }
        if(phase!=PIVOT&&phase!=VERIFY)seek(true,preferred);
        return false;
    }
    private void arrow(int g,int m){
        goal=-1;pose=g;lastCueFace=g/4;waiting=false;
        cue=Grip.local(g,m);
        phase=other>=0?FIX:GUIDE;
    }
    // A partial reading is independent of the full-grid vote run. Do not
    // reconstruct or submit a synthetic nine-sticker observation.
    void partial(int grip,boolean after){
        settled=true;pose=grip;
        if(after){phase=ACCEPT;cue=goal=-1;return;}
        tracker.armed=tracker.unchanged=true;
        tracker.grip=grip;tracker.poses=1<<grip;
        arrow(grip,move);
    }
    private boolean observable(int f){
        if(score[f]==0)return false;
        // A resolved side hint can orient a symmetric face. If a single-view
        // proof is available elsewhere, avoid a deliberately ambiguous cue.
        return score[f]%100>=40||highest<140;
    }
    private void clearTies(){
        ambiguousMask=0;ambiguousFace=-1;
    }
    private int correction(int actual){
        if(move/3!=actual/3)return Puzzle.inverse(actual);
        return 3*(move/3)+(move-actual+4)%4-1;
    }
    // Check a changed view independently even when the grip and lighting
    // differ from the last instruction. Losing the grid is never a turn.
    boolean read(byte[] grid,int top,boolean skew,long now){
        if(phase==ACCEPT)return false;
        cue=-1;pose=-1;
        int center=n==3?grid[4]:-1;
        if(ambiguousMask!=0&&now-ambiguousAt>7000)clearTies();
        if(skew){
            // Perspective samples cannot issue actions, establish a new
            // baseline, arm a turn, change the plan or report a wrong turn.
            if(!tracker.armed||Grip.matches(n,tracker.state,grid)!=0||
                tracker.candidates(grid)!=mask(move)){
                if(phase!=PIVOT&&phase!=VERIFY)seek(true,preferred);
                return false;
            }
            phase=ACCEPT;pose=Grip.single(Grip.matches(n,tracker.after[move],grid));return true;
        }
        // Only combine tied evidence from distinct centers within this
        // short window. A changed sticker cannot be voted in by prediction.
        tracker.forget();
        int kind=tracker.observe(grid,top,true);
        // A changed, complete grid already ruled out all 24 original
        // grips but left (e.g.) a quarter vs a half turn tied. A second
        // complete grid can distinguish the two even if that grid alone
        // would also fit the unturned cube. Never begin this proof with
        // an unchanged view. Every new image has its own stability gate.
        if(ambiguousMask!=0&&tracker.armed&&now>=ambiguousAt&&now-ambiguousAt<=3800&&
           (n==2||center!=ambiguousFace)&&(kind==HOLD||kind==AMBIGUOUS||n==2&&kind==CHECK)&&
           (ambiguousMask&tracker.candidates(grid))==mask(move)){
            kind=EXPECTED;
        }
        if(kind==CHECK&&n==2&&Integer.bitCount(tracker.choices)>1){
            ambiguousMask=tracker.choices;ambiguousAt=now;
        }
        if(kind==CHECK&&n==3){
            int bits=tracker.choices;
            if(ambiguousFace!=center&&ambiguousMask!=0&&(ambiguousMask&bits)!=0)
                bits&=ambiguousMask;
            int m=Grip.single(bits);
            if(m==move||paired!=0&&bits==paired)kind=EXPECTED;
            else if(m>=0){kind=OTHER;tracker.alternate=m;}
            else{
                ambiguousMask=bits;ambiguousFace=center;ambiguousAt=now;
                seek(true,probe(center,bits));return false;
            }
        }
        if(kind==EXPECTED){
            phase=ACCEPT;pose=Grip.single(Grip.matches(n,tracker.after[move],grid));
            return true;
        }
        if(kind==OTHER){
            clearTies();other=tracker.alternate;
            int g=Grip.single(Grip.matches(n,tracker.after[other],grid));
            int fix=correction(other);
            if(g>=0&&g/4%3!=fix/3%3){
                // For a correction on the planned layer, prefer a face
                // which will unambiguously confirm the original target.
                if(move/3==other/3&&!observable(g/4)&&preferred>=0)
                    seek(true,preferred);
                else arrow(g,fix);
            }else seek(true,move/3==other/3?preferred:correctionFace(other));
            return false;
        }
        if(kind==HOLD||kind==AMBIGUOUS){
            pose=tracker.grip;
            if(other>=0&&Grip.matches(n,tracker.after[other],grid)!=0){
                seek(true,move/3==other/3?preferred:correctionFace(other));return false;
            }
            other=-1;
            if(ambiguousMask!=0&&Grip.matches(n,tracker.after[move],grid)!=0){
                seek(true,probe(center,ambiguousMask));return false;
            }
            clearTies();
            if(paired!=0&&pose<0&&tracker.poses!=0&&observable(center)){
                pose=Integer.numberOfTrailingZeros(tracker.poses);
                tracker.armed=true;
            }
            if(pose>=0&&observable(pose/4))arrow(pose,move);
            else {
                boolean post=waiting&&Grip.matches(n,tracker.after[move],grid)!=0;
                seek(post,preferred);
            }
            return false;
        }
        if(kind==CHECK)seek(true,preferred);
        else if(phase!=PIVOT&&phase!=VERIFY){
            phase=CONFLICT;goal=preferred;
        }
        return false;
    }
    private int correctionFace(int actual){
        for(int f=0;f<6;f++){
            byte[] v=face(tracker.after[actual],f);
            if(Grip.single(Grip.matches(n,tracker.after[actual],v))>=0&&
                Grip.matches(n,tracker.state,v)==0&&tracker.candidates(v)==mask(actual))return f;
        }
        return -1;
    }
}
