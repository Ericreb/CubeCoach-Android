package dev.cubecoach.vision;

import java.util.Arrays;
import java.util.Random;
import static dev.cubecoach.vision.Grip.Tracker.*;

/** Headless checks at the boundary between classified face grids and the
 * live guide. No camera, UI or timing assumptions are needed here. */
public final class GripCheck {
    // Neighbours around each world face, clockwise from the top. This table
    // and the pixel rotation below are independent of Grip and ScanPose.
    private static final int[][] EDGES={
        {5,1,2,4},{0,5,3,2},{0,1,3,4},{2,1,5,4},{0,2,3,5},{0,4,3,1}
    };
    private static void check(boolean ok,String what){
        if(!ok)throw new AssertionError(what);
    }
    private static byte[] photo(int n,byte[] cube,int g){
        int start=g/4*n*n;
        byte[] image=Arrays.copyOfRange(cube,start,start+n*n);
        for(int k=0;k<g%4;k++){
            byte[] old=image.clone();
            for(int i=0;i<n*n;i++)image[i]=old[(n-1-i%n)*n+i/n];
        }
        return image;
    }
    private static int face(int g,int local){
        int front=g/4;
        if(local==2)return front;
        if(local==5)return (front+3)%6;
        int edge=local>2?local-1:local;
        return EDGES[front][(edge-g)&3];
    }
    private static byte[] orient(int n,byte[] cube,int g){
        byte[] result=new byte[cube.length];
        for(int f=0;f<6;f++){
            int front=face(g,f),up=face(g,EDGES[f][0]),turns=0;
            while(EDGES[front][(-turns)&3]!=up)turns++;
            System.arraycopy(photo(n,cube,4*front+turns),0,result,f*n*n,n*n);
        }
        return result;
    }
    private static byte[] moved(int n,byte[] state,int move){
        byte[] result=state.clone();
        Puzzle.turn(n,result,move);
        return result;
    }
    private static void geometry(int n){
        // Number every sticker separately: coincident colours cannot hide a
        // reversed direction or a wrong adjacent strip.
        byte[] tags=new byte[6*n*n];
        for(int i=0;i<tags.length;i++)tags[i]=(byte)i;
        for(int g=0;g<24;g++){
            byte[] local=orient(n,tags,g);
            check(Grip.matches(n,tags,photo(n,tags,g))==(1<<g),"grip lookup");
            for(int m=0;m<18;m++){
                int r=Grip.local(g,m);
                check(face(g,r/3)==m/3&&r%3==m%3,"local notation");
                check(Grip.world(g,r/3)==m/3,"world notation");
                check(Arrays.equals(moved(n,local,r),orient(n,moved(n,tags,m),g)),
                      "orientation n="+n+" grip="+g+" move="+m);
            }
        }
    }

    private static void regrip(int n,byte[] state){
        Grip.Tracker t=new Grip.Tracker(n,state,0);
        for(int g=0;g<24;g++){
            int code=t.observe(photo(n,state,g),-1,true);
            check(code==HOLD||code==AMBIGUOUS,"regrip advanced");
            check(t.unchanged && (t.poses&(1<<g))!=0 && t.alternate<0,"lost actual pose");
            if(code==AMBIGUOUS)check(t.grip<0,"assumed ambiguous pose");
            else{
                check(t.grip>=0&&(t.poses&(1<<t.grip))!=0,"impossible displayed pose");
                int groups=n==2?9:18;
                check(Grip.local(t.grip,0)%groups==Grip.local(g,0)%groups,"wrong displayed turn");
            }
        }
        check(Arrays.equals(state,t.state)&&t.move==0,"regrip changed plan");
    }
    private static boolean accepted(int n,byte[] state,int next,int actual){
        Grip.Tracker t=new Grip.Tracker(n,state,next);
        byte[] changed=moved(n,state,actual);
        for(int g=0;g<24;g++){
            byte[] image=photo(n,changed,g);
            if(Grip.matches(n,state,image)==0)
                check(t.observe(image,-1,true)==LOST,"advanced before seeing the initial state");
        }
        for(int g=0;g<24&&!t.armed;g++)t.observe(photo(n,state,g),-1,true);
        if(!t.armed)return false;
        check(t.observe(null,-1,true)==LOST,"missing frame");
        int groups=n==2?9:18;
        boolean expected=next%groups==actual%groups;
        for(int g=0;g<24;g++){
            byte[] image=photo(n,changed,g);
            int result=t.observe(image,-1,false);
            check(result==HOLD||result==AMBIGUOUS||result==CHECK,"advanced during motion");
            result=t.observe(image,-1,true);
            if(result==HOLD||result==AMBIGUOUS||result==CHECK)continue;
            check(result==(expected?EXPECTED:OTHER),"wrong transition n="+n+" actual="+actual);
            check(expected?t.alternate<0:t.alternate%groups==actual%groups,"wrong detected move");
            check(Arrays.equals(t.state,state)&&t.move==next,"detection mutated plan");
            return true;
        }
        return false;
    }
    private static void turns(int n){
        Random rng=new Random(503);
        int correct=0,wrong=0;
        for(int i=0;i<16;i++){
            byte[] s=Puzzle.mixed(n,rng);
            regrip(n,s);
            for(int m=0;m<18;m++){
                if(accepted(n,s,m,m))correct|=1<<m;
                if(accepted(n,s,(m+3)%18,m))wrong|=1<<m;
            }
        }
        check(correct==0x3ffff&&wrong==0x3ffff,"not all 18 moves identified");
    }
    private static void solids(int n){
        byte[] solved=Puzzle.clean(n);
        for(int g=0;g<24;g++){
            // Select an adjacent layer so different rolls require different arrows.
            Grip.Tracker t=new Grip.Tracker(n,solved,((g/4+1)%6)*3);
            byte[] uniform=photo(n,solved,g);
            check(t.observe(uniform,-1,true)==AMBIGUOUS,"pure face guessed");
            check(Integer.bitCount(t.poses)==4,"pure face roll");
            int code=t.observe(uniform,face(g,0),true);
            if(n==3)check(code==HOLD&&t.grip==g,"neighbour did not resolve roll");
            else check(code==AMBIGUOUS,"2x2 assumed fixed centers");
        }
        for(int m=0;m<18;m++){
            byte[] s=moved(n,solved,m);
            int[] main=Puzzle.solve(n,s);
            check(main.length==1&&main[0]>=0,"one-turn solution");
            if(n==2&&m%3==1){
                // The four striped faces form two pairs under a 180° regrip.
                // Despite this ambiguity the proposed physical turn is equivalent.
                Grip.Tracker symmetric=new Grip.Tracker(n,s,main[0]);
                for(int g=0;g<24;g++){
                    byte[] seen=photo(n,s,g);
                    int bits=Grip.matches(n,s,seen);
                    check(Integer.bitCount(bits)>=2,"ambiguous 2x2 half-turn");
                    if(g/4%3==m/3%3)continue;
                    check(symmetric.observe(seen,-1,true)==HOLD&&symmetric.armed,"equivalent action unavailable");
                    int shown=Grip.local(symmetric.grip,main[0]);
                    check(shown>=0&&shown<15,"equivalent move hidden");
                    for(int h=0;h<24;h++)if((bits&(1<<h))!=0)
                        check(Grip.local(h,main[0])%9==shown%9,"non-equivalent action chosen");
                }
            }
            check(accepted(n,s,main[0],Puzzle.inverse(m)),"did not detect final move "+m);
            for(int f=0;f<6;f++)if(f!=main[0]/3)
                check(Grip.opening(n,s,f,main)==null,"pointless detour for one turn");
            if(n==3){
                FaceAlignment pending=FaceAlignment.find(3,s);
                check(pending.legal.size()>1,"expected ambiguous reconstruction");
                int g=((m/3+1)%6)*4+1;
                byte[] side=photo(n,s,g);
                check(Grip.distinguish(pending,side,-1)==null,"guessed without adjacent evidence");
                check(Arrays.equals(Grip.distinguish(pending,side,face(g,0)),s),"wrong reconstruction");
                int fixed=m/3*4;
                check(Grip.distinguish(pending,photo(n,s,fixed),face(fixed,0))==null,
                      "a shared pure face selected an arbitrary reconstruction");
            }
        }
    }
    private static int compare(int n,byte[] s){
        byte[] original=s.clone();
        int[] main=Puzzle.solve(n,s);
        check(main.length>=2&&main[0]>=0,"missing base solution");
        int alternatives=0;
        for(int f=0;f<6;f++){
            int[] plan=Grip.opening(n,s,f,main);
            if(f==main[0]/3)check(Arrays.equals(plan,main),"discarded base plan");
            if(plan==null)continue;
            if(f!=main[0]/3)alternatives++;
            check(plan[0]/3==f,"wrong required opening");
            for(int i=1;i<plan.length&&plan[i]/3%3==f%3;i++)
                check(n==3&&plan[i]/3!=f,"cancellable opening");
            byte[] replay=original.clone();
            for(int m:plan)Puzzle.turn(n,replay,m);
            check(Puzzle.complete(n,replay),"invalid comparison plan");
        }
        check(Arrays.equals(s,original),"comparison altered initial state");
        return alternatives;
    }
    public static void main(String[] args){
        for(int n=2;n<=3;n++){
            geometry(n);
            turns(n);
            solids(n);
        }
        // U and D commute. Both two-move openings are valid on a 3x3.
        check(compare(3,moved(3,moved(3,Puzzle.clean(3),0),9))>0,"no 3x3 alternative");
        check(compare(2,Puzzle.mixed(2,new Random(99)))>0,"no 2x2 alternative");
        System.out.println("PASS 864 grip/move permutations, 768 regrips, expected and off-plan turns, "+
                           "36 final moves incl. 6 symmetric 2x2 cases, uniform faces, ambiguous scans and opening replays");
    }
}
