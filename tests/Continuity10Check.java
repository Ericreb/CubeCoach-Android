package dev.cubecoach.vision;

import static dev.cubecoach.vision.SightCheck.*;

/** Alternate two measured faces and a single matching face at the detector
 * boundary. No populated frame is synthesized by the verifier itself. */
public final class Continuity10Check {
    private static final int G=18,E=1,H=FlankCheck.neighbor(G,E),MOVE=3;
    private static final byte[] A=moved(RedCaseCheck.initial(),6),B=moved(A,MOVE);
    private static Scan flat(byte[] state,int g){
        Scan s=new Scan(3);
        s.located=s.aligned=s.stable=true;s.quality=s.seen=9;
        s.w=240;s.h=320;s.x=45;s.y=85;s.side=150;
        System.arraycopy(view(state,g),0,s.cells,0,9);
        return s;
    }
    private static Scan pair(byte[] state){return Tilt61Check.pair(state,G,E,36);}
    private static Follow armed(){
        Follow f=new Follow(new Sight(3,A,MOVE));
        for(int k=0;k<8;k++)check(!f.frame(pair(A),null,-1,1000+k*50),"advanced before");
        check(f.base.cue>=0,"no initial cue");
        return f;
    }
    private static void alternate(int g){
        Follow f=armed();
        for(int k=0;k<17;k++){
            Scan s=k%2==1?flat(B,g):k%4==0?pair(B):Tilt61Check.pair(B,H,E^2,40);
            boolean accepted=f.frame(s,null,-1,1500+k*33);
            check(accepted==(k==16),"gap time counted, lost proof or early acceptance "+k);
            if(k%2==1)check(f.pairGrip<0&&f.pairEdge<0&&f.pairResult==Witness.UNKNOWN,"ghost geometry");
        }
        check(!f.frame(pair(B),null,-1,2200),"double count");
    }
    private static Follow partialRun(){
        Follow f=armed();
        for(int j=0;j<3;j++)check(!f.frame(pair(B),null,-1,1500+90*j),"early count");
        return f;
    }
    private static void resetOn(Scan s,int delta){
        Follow f=partialRun();
        check(!f.frame(s,null,-1,1710),"flat counted as pair");
        check(!f.frame(pair(B),null,-1,1680+delta)&&f.votes==1,"joined interrupted votes");
    }
    private static void negatives(){
        resetOn(flat(B,0),120);
        resetOn(flat(B,G^1),120);
        resetOn(flat(B,G),145);
        resetOn(new Scan(3),120);
        Scan wrong=flat(B,G);wrong.cells[0]=(byte)((wrong.cells[0]+1)%6);
        resetOn(wrong,120);
        Scan missing=pair(B);missing.neighbor[4]=-1;
        resetOn(missing,120);
        Follow f=partialRun();
        f.reset();
        check(!f.frame(pair(B),null,-1,1800)&&f.votes<=1,"stale proof after pause");
        f=armed();
        for(int i=0;i<40;i++){
            Scan s=i%2==0?pair(A):flat(A,G);
            check(!f.frame(s,null,-1,1500+40*i),"regrip counted as a turn");
        }
        f=armed();
        byte[] other=moved(A,5);
        for(int i=0;i<40;i++){
            Scan s=i%2==0?pair(other):flat(other,G);
            check(!f.frame(s,null,-1,1500+40*i),"inverse accepted");
        }
    }
    private static void baseline(int grip,int result,long t,boolean kept){
        Sight sight=new Sight(3,A,6);
        Scan s=flat(A,8);
        sight.tracker.armed=true;sight.phase=Sight.GUIDE;sight.cue=6;
        PartialGuide visible=new PartialGuide();
        visible.visible=9;
        System.arraycopy(s.cells,0,visible.cells,0,9);
        FrontTurn turn=new FrontTurn();
        int[] pixels=new int[s.w*s.h];
        check(turn.update(sight,s,pixels,visible,6,8,-1,1000)<0,"baseline advanced");
        turn.bridge(sight,grip,1,result,t);
        s.roll=(float)Math.toRadians(18);
        sight.cue=-1;
        check(turn.update(sight,s,pixels,visible,6,8,-1,t+33)<0&&turn.pending()==kept,"front continuity");
    }
    public static void main(String[] args){
        alternate(G);alternate(H);negatives();
        baseline(8,Witness.BEFORE,1033,true);
        baseline(9,Witness.BEFORE,1033,false);
        baseline(8,Witness.UNKNOWN,1033,false);
        baseline(8,6,1033,false);
        baseline(8,Witness.BEFORE,1130,false);
        System.out.println("PASS compatible one/two-face handoffs, excluded gaps, stale/changed/rolled views, "+
            "pause, inverse, once-only acceptance and front baseline");
    }
}
