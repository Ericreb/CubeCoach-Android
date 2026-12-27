package dev.cubecoach.vision;

import java.util.Random;
import static dev.cubecoach.vision.SightCheck.*;

/** Device-independent two-plane follow tests. Include the actual pixel and
 * JNI path in addition to exact grids, so fitting failures affect coverage. */
public final class Tilt61Check {
    private static final int G=18, E=1, MOVE=3;
    private static final byte[] START=moved(RedCaseCheck.initial(),6);
    private static final byte[] END=moved(START,MOVE);

    static Scan pair(byte[] state,int g,int edge,int degrees){
        Scan s=new Scan(3);
        s.oblique=true;s.edge=edge;s.quality=s.seen=9;
        s.tilt=(float)Math.toRadians(degrees);
        System.arraycopy(view(state,g),0,s.cells,0,9);
        System.arraycopy(view(state,FlankCheck.neighbor(g,edge)),0,s.neighbor,0,9);
        return s;
    }

    // The detector may name opposite faces of the SAME shared edge as its
    // primary face every other frame. They must count as one observation.
    static int alternating(Follow f,byte[] a,int g,int e,long start,int n){
        Scan left=pair(a,g,e,44),right=pair(a,FlankCheck.neighbor(g,e),e^2,43);
        int count=0;
        for(int i=0;i<n;i++){
            if(f.frame((i&1)==0?left:right,null,-1,start+i*67))count++;
            if(f.base.phase==Sight.ACCEPT)continue;
            check(f.pairGrip==g&&f.pairEdge==e&&f.swapped==((i&1)==1),"flipped reference");
            check(f.votes==i+1,"dropped vote "+i);
        }
        return count;
    }

    static void exact(){
        int[] keys=new int[96];
        for(int g=0;g<24;g++)for(int e=0;e<4;e++){
            int k=Witness.pairKey(g,e);
            check(k==Witness.pairKey(FlankCheck.neighbor(g,e),e^2),"pair identity");
            keys[k]++;
        }
        for(int n:keys)check(n==0||n==2,"merged different views");
        Follow f=new Follow(new Sight(3,START,MOVE));
        for(int i=0;i<8;i++)check(!f.frame(pair(END,G,E,43),null,-1,67*i),"unarmed");
        check(alternating(f,START,G,E,1000,4)==0&&f.base.cue<0,"early cue");
        check(!f.frame(pair(START,G,E,42),null,-1,1268)&&f.base.cue==Grip.local(G,MOVE),"no cue");
        Scan missing=pair(END,G,E,42);missing.neighbor[4]=-1;
        check(!f.frame(missing,null,-1,1335)&&f.votes==0&&f.pairGrip<0&&
            f.base.cue<0&&f.base.phase==Sight.VERIFY,"stale guide after losing center");
        check(alternating(f,END,G,E,1500,3)==0,"early accept");
        check(!f.frame(missing,null,-1,1701)&&f.votes==0,"missing center");
        check(alternating(f,END,G,E,1768,4)==0,"split votes");
        check(alternating(f,END,G,E,2600,9)==1,"lost or repeated turn");
        for(int wrong:new int[]{4,5}){
            f=new Follow(new Sight(3,START,MOVE));
            check(alternating(f,START,G,E,1000,8)==0&&f.base.phase==Sight.GUIDE,"held");
            check(alternating(f,moved(START,wrong),G,E,1600,7)==0&&f.base.other==wrong&&
                f.base.phase==Sight.FIX&&f.base.cue==Grip.local(G,wrong==4?5:4),"wrong turn");
            check(!f.frame(missing,null,-1,2070)&&f.base.cue<0&&f.base.phase==Sight.VERIFY,
                "stale correction");
            check(alternating(f,END,G,E,2150,7)==1,"correction");
        }
        int h=FlankCheck.neighbor(G,E);
        f=new Follow(new Sight(3,START,MOVE));
        alternating(f,START,G,E,1000,8);
        for(int j=0;j<8;j++)
            check(!f.frame(pair(START,h,E^2,30),null,-1,1600+67*j),"whole turn");
        check(f.pairGrip==h&&f.base.cue==Grip.local(h,MOVE),"did not rebase");
        // On this cube B' changes neither visible grid of grip 0 / edge 2.
        // It must not revive the original guidance, even after a correction.
        byte[] a=RedCaseCheck.initial(),hidden=moved(a,17);
        for(int goal:new int[]{17,15}){
            f=new Follow(new Sight(3,a,goal));
            check(alternating(f,a,0,0,1000,7)==0&&f.base.cue>=0,"initial B");
            if(goal!=17)check(alternating(f,hidden,0,0,1600,7)==0&&
                f.base.phase==Sight.FIX,"initial B correction");
            check(alternating(f,hidden,0,2,2200,7)==0&&f.base.cue<0&&
                f.base.phase==Sight.VERIFY,"repeated ambiguous B");
        }
        System.out.println("PASS pair crossover, local cues, unarmed/partial holds, wrong turns, regrip");
    }

    static void route(){
        byte[] a=RedCaseCheck.initial();
        int[][] bank=new int[6][];
        int[] path=Comfort.choose(a,Grip.compare(3,a,Puzzle.solve(3,a),bank),bank,4);
        for(int i=0;i<path.length;i++){
            Follow f=new Follow(Sight.start(3,a,path,i));
            int e=Witness.edge(f.base,G);
            check(e>=0,"no usable edge "+i);
            check(alternating(f,a,G,e,1000,7)==0&&f.base.cue==Grip.local(G,path[i]),"guide "+i);
            Puzzle.turn(3,a,path[i]);
            check(alternating(f,a,G,e,1600,7)==1,"step "+i);
        }
        check(Puzzle.complete(3,a),"incomplete");
        System.out.println("PASS "+path.length+" steps on alternating two-plane grids");
    }

    // Start with two visible faces and turn the front layer without ever
    // returning to a square view. Sweep all 24 holds and four sides.
    static void tiltedStart(int angle){
        byte[] start=RedCaseCheck.initial();
        int correct=0;
        for(int g=0;g<24;g++)for(int e=0;e<4;e++){
            int move=g/4*3+g%3;
            Follow f=new Follow(new Sight(3,start,move));
            int[] p=FlankCheck.frame(start,g,e,angle,3);
            Scan s=FlankCheck.scan(p);
            for(int i=0;i<7;i++)check(!f.frame(s,p,-1,1000+i*67),"unmoved");
            if(f.base.cue<0)continue;
            check(f.pairGrip>=0&&f.base.cue==Grip.local(f.pairGrip,move),"tilted arrow");
            p=FlankCheck.frame(moved(start,move),g,e,angle,3);
            s=FlankCheck.scan(p);
            for(int i=0;i<7;i++)if(f.frame(s,p,-1,1600+i*67))correct++;
        }
        check(correct>=90,"tilted start "+correct);
        System.out.println("Tilt "+angle+" deg from first frame, "+correct+"/96 guided and confirmed");
    }

    static void replay(int angle){
        int n=20,correct=0;
        int[] flat=frame(START,G);
        Scan front=FlankCheck.scan(flat);
        for(int move:new int[]{MOVE,-1,4,5}){
            Random rnd=new Random(60);
            byte[] end=move<0?START:moved(START,move);
            int wins=0;
            for(int k=0;k<n;k++){
                Follow f=new Follow(new Sight(3,START,MOVE));
                Scan s=new Scan(3);s.follow=true;
                for(int i=0;i<8;i++)check(!f.frame(front,flat,-1,1000+i*100),"flat advanced");
                check(f.base.cue==Grip.local(G,MOVE),"flat cue");
                int dx=rnd.nextInt(17)-8,roll=rnd.nextInt(17)-8;
                for(int j=0;j<10;j++){
                    int[] p=FlankCheck.render(end,G,E,angle+rnd.nextInt(5)-2,roll+rnd.nextInt(5)-2,
                        2.85,313,dx+rnd.nextInt(5)-2,-dx,0);
                    long t=2000+j*67;
                    s.push(p,240,320,.5f,.5f,.68f,t);
                    if(f.frame(s,p,-1,t))wins++;
                }
            }
            if(move==MOVE)correct=wins;
            else check(wins==0,"advanced "+wins+" times on "+move);
        }
        System.out.println("Tilt "+angle+" ±2 deg, jittered synthetic clips "+correct+"/"+n+
            " confirmed, 0/"+(3*n)+" false advances");
        check(correct>=16,"tilt coverage");
    }

    public static void main(String[] args){
        exact();route();tiltedStart(25);tiltedStart(45);replay(45);replay(25);
    }
}
