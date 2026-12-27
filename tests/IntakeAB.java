package dev.cubecoach.vision;
import java.util.*;
/** Compare frontal color intake, not screen orientation or the full UI.
 * Use a fresh pose per face and ground truth for the already scanned faces,
 * to avoid counting one early error six times. Same pixels on both builds.
 * See intake-ab.sh for the switch between version-specific implementations.
 */
public final class IntakeAB {
    private static int[] finger(byte[] cube,int face,int degrees,int finger,int dx){
        int[] pixels=FlowCheck.frame(cube,face,degrees,120+dx,160,150);
        double angle=Math.toRadians(degrees),u=finger%3-1,v=finger/3-1;
        int x=(int)Math.round(120+dx+50*(Math.cos(angle)*u-Math.sin(angle)*v));
        int y=(int)Math.round(160+50*(Math.cos(angle)*v+Math.sin(angle)*u));
        for(int j=-17;j<=17;j++)for(int i=-17;i<=17;i++)
            pixels[x+i+(y+j)*240]=0xffd39682;
        return pixels;
    }
    public static void main(String[] args) {
       for(int occlusion=0;occlusion<2;occlusion++){
        Random random=new Random(8026);
        int right=0,wrong=0;
        for(int trial=0;trial<3;trial++){
            byte[] cube=Puzzle.mixed(3,random),state=ScanCheck.empty(3),prev=null;
            for(int face:Scan.ORDER){
                Scan s=new Scan(3);s.follow=true;
                ScanPose pose=new ScanPose(3);
                SolidCapture solid=new SolidCapture();
                // BEGIN FUSION
                CaptureFusion fusion=new CaptureFusion();
                // END FUSION
                int angle=random.nextInt(31)-15;
                for(int i=0;i<20;i++){
                    long t=1000+i*45L;
                    int[] p=occlusion!=0?finger(cube,face,angle,i<6?6:8,i&1):FlowCheck.frame(cube,face,angle,120+(i&1),160,150);
                    s.push(p,240,320,.5f,.5f,.68f,t);
                    Flank flank=s.edge<0?s.wide(p):null;
                    if(s.oblique)continue;
                    int f=pose.observed(s,state,face);
                    boolean extra=solid.push(s,p,state,f,prev,t);
                    boolean admit=false,safe=true;
                    byte[] data=s.cells;
                    boolean reliable=true;
                    // BEGIN FUSION
                    if(flank==null){
                        admit=fusion.push(s,p,state,prev,t,!s.filled(state,f))&&fusion.showing&&fusion.face==f;
                        safe=fusion.rawSafe;
                        reliable=fusion.verifiedGrid||s.solidGrid||solid.watching()||
                            (s.solid&&s.located&&s.evidence>=80)||(!s.located&&s.ready);
                        if(admit)data=fusion.preview;
                    }else fusion.reset();
                    // END FUSION
                    boolean seen=reliable&&pose.update(s,state,f);
                    if(admit||s.stable&&safe&&seen&&(extra||s.mayAutoSave(state,f,prev))&&s.untouched(state,f)&&s.quality==9&&s.seen==9&&s.fits(state,f)&&!Arrays.equals(prev,s.cells)){
                        if(f==face&&Arrays.equals(data,Arrays.copyOfRange(cube,face*9,face*9+9)))right++;else wrong++;
                        break;
                    }
                }
                prev=Arrays.copyOfRange(cube,9*face,9*face+9);
                System.arraycopy(prev,0,state,9*face,9);
            }
        }
        System.out.println("covered "+occlusion+" correct "+right+" wrong "+wrong+" wait "+(18-right-wrong));
       }
    }
}
