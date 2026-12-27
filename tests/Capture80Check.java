package dev.cubecoach.vision;

import java.util.Arrays;
import java.util.Random;

/** Camera-independent intake regressions. No image from a user's session is embedded. */
public final class Capture80Check {
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static final byte[] ORANGE={2,1,4,0,4,4,4,3,0};
    private static byte[] covered(byte[] face,int... hidden){
        byte[] result=face.clone();
        for(int i:hidden)result[i]=-1;
        return result;
    }

    private static void temporal(){
        Scan s=new Scan(3);s.aligned=s.follow=s.located=true;s.side=150;s.evidence=86;
        CaptureFusion f=new CaptureFusion();
        byte[] state=ScanCheck.empty(3);
        System.arraycopy(ORANGE,0,s.cells,0,9);
        byte[] left=covered(ORANGE,0,6),right=covered(ORANGE,2,8);
        for(int i=0;i<12;i++)
            check(!f.sample(s,left,state,null,50L*i),"never saw the left corners");
        check(f.verified==7&&f.preview[6]<0&&!f.rawSafe,"hidden sticker was inferred");
        s.located=false;
        check(!f.push(s,null,state,null,600,true)&&!f.showing,"lost grid used as evidence");
        s.located=true;
        check(!f.sample(s,right,state,null,650),"one frame is not confirmation");
        check(!f.sample(s,right,state,null,700),"two frames are not confirmation");
        check(f.sample(s,right,state,null,750),"short tracking outage reset reliable votes");
        check(f.verified==9&&f.remembered==(1<<2|1<<8)&&Arrays.equals(f.preview,ORANGE),"wrong recalled colors");
        check(Arrays.equals(s.cells,ORANGE)&&Arrays.equals(state,ScanCheck.empty(3)),"mutated live scan");

        // Two complementary masks with three covered stickers each.
        f.reset();
        for(int i=0;i<12;i++){
            byte[] six=i<6?covered(ORANGE,0,3,7):covered(ORANGE,1,5,6);
            boolean ready=f.sample(s,six,state,null,i*40L);
            check(ready==(i>=10),"6/9 temporal window");
        }
        check(Arrays.equals(f.preview,ORANGE),"6/9 wrong face");
        // Even a good vote expires while a finger obscures that position.
        for(int i=12;i<37;i++){
            boolean ready=f.sample(s,covered(ORANGE,1,5,6),state,null,i*40L);
            if(i>31)check(!ready&&f.verified==6,"long mask retained stale stickers");
        }
        // Regrip, one-cell jump, out-of-order camera data, long dropout,
        // lost face, contradiction, or angle wrap invalidate the old evidence.
        for(int kind=0;kind<8;kind++){
            f.reset();s.x=0;s.roll=0;s.side=150;
            System.arraycopy(ORANGE,0,s.cells,0,9);
            for(int i=0;i<7;i++)check(!f.sample(s,left,state,null,100L*i),"missing left corners");
            long start=700;byte[] active=right.clone();
            switch(kind){
                case 0:s.x+=s.side/3;break;
                case 1:s.roll=.69f;break;
                case 2:start=590;break;
                case 3:start=1200;break;
                case 4:s.cells[4]=active[4]=2;break;
                case 5:active[3]=2;break;
                case 6:s.side=110;break;
                default:s.oblique=true;f.push(s,null,state,null,650,true);s.oblique=false;
            }
            for(int i=0;i<9;i++)
                check(!f.sample(s,active,state,null,start+50*i),"mixed two captures "+kind);
        }
        s.side=150;s.x=0;s.roll=0;
        for(int kind=0;kind<6;kind++){
            f.reset();state=ScanCheck.empty(3);byte[] data=ORANGE.clone(),previous=null;
            switch(kind){
                case 0:Arrays.fill(data,(byte)4);break;
                case 1:Arrays.fill(data,(byte)4);data[0]=0;break;
                case 2:previous=data.clone();break;
                case 3:state[4*9+1]=2;break;
                case 4:Arrays.fill(state,0,9,(byte)0);break;
                case 5:data[4]=-1;break;
            }
            for(int i=0;i<15;i++)check(!f.sample(s,data,state,previous,50L*i),"safety gate "+kind);
        }
        check(!f.push(new Scan(2),null,state,null,950,true),"2x2 must stay ordered");
    }

    // The old center probe can label skin as orange. Occlude one sticker at
    // a time; no input frame has all nine visible, even for a single instant.
    private static int[] finger(byte[] cube,int face,int degrees,int finger,int dx){
        int[] pixels=FlowCheck.frame(cube,face,degrees,120+dx,160,150);
        double angle=Math.toRadians(degrees),u=finger%3-1,v=finger/3-1;
        int x=(int)Math.round(120+dx+50*(Math.cos(angle)*u-Math.sin(angle)*v));
        int y=(int)Math.round(160+50*(Math.cos(angle)*v+Math.sin(angle)*u));
        for(int j=-17;j<=17;j++)for(int i=-17;i<=17;i++)
            pixels[x+i+(y+j)*240]=0xffd39682;
        return pixels;
    }
    private static void pipeline(){
        Random random=new Random(8026);
        int recorded=0;
        for(int trial=0;trial<3;trial++){
            byte[] cube=Puzzle.mixed(3,random),state=ScanCheck.empty(3);
            byte[] previous=null;
            for(int face:Scan.ORDER){
                Scan s=new Scan(3);s.follow=true;
                CaptureFusion f=new CaptureFusion();
                int angle=random.nextInt(31)-15;
                boolean saved=false;
                for(int i=0;i<20;i++){
                    long t=i*45L;
                    int[] pixels=finger(cube,face,angle,i<6?6:8,i&1);
                    s.push(pixels,240,320,.5f,.5f,.68f,t);
                    if(s.wide(pixels)!=null){f.reset();continue;}
                    if(f.push(s,pixels,state,previous,t,true)){
                        check(t>=380&&f.remembered==(1<<8),"premature or inconsistent capture");
                        check(f.face==face&&Arrays.equals(f.preview,Arrays.copyOfRange(cube,9*face,9*face+9)),"wrong color");
                        previous=f.preview.clone();
                        System.arraycopy(previous,0,state,9*face,9);
                        saved=true;recorded++;break;
                    }
                    check(!s.mayAutoSave(state,face,previous)||!f.rawSafe,"unsafe legacy commit");
                }
                check(saved,"missed face "+face+" trial "+trial);
            }
            check(Puzzle.check(3,state)==0&&Arrays.equals(cube,state),"six-face reconstruction");
            for(int move:Puzzle.solve(3,state)){
                check(move>=0,"missing solution");Puzzle.turn(3,state,move);
            }
            check(Puzzle.complete(3,state),"solve failed");
        }
        System.out.println("PASS 3x3 occlusion intake: "+recorded+" moving masks, 3 exact six-face solves, stale, displaced and ambiguous samples rejected");
    }
    private static void revisit(){
        Scan s=new Scan(3);s.follow=true;
        CaptureFusion f=new CaptureFusion();
        byte[] state=ScanCheck.empty(3);
        System.arraycopy(ORANGE,0,state,36,9);
        for(int angle=0;angle<360;angle+=90){
            int[] p=finger(ORANGE,0,angle,6,0);
            s.push(p,240,320,.5f,.5f,.68f,1000+angle);
            check(!f.push(s,p,state,null,1000+angle,false),"must not replace a stored face");
            check(f.verifiedGrid&&f.seenTurn==angle/90,"stored face rotation "+angle);
            s.y-=s.side/3;
            f.push(s,p,state,null,1050+angle,false);
            check(!f.verifiedGrid&&f.seenTurn<0,"off-by-one crop acquired");
        }
        byte[] clash=ORANGE.clone();clash[0]=1;
        check(CaptureFusion.matchingTurns(state,clash)==0,"conflicting orientation");
    }
    public static void main(String[] args){temporal();revisit();pipeline();}
}
