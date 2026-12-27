package dev.cubecoach.vision;

import java.io.File;
import javax.imageio.ImageIO;
import static dev.cubecoach.vision.SightCheck.check;

/**
 * Optional offline check for the v0.8.0 recording. No footage is distributed.
 * Replay only the turn itself. The previous app's large mint arrow covers
 * parts of the reference grid, so use a separate synthetic initial lock
 * matching the recorded face, roll, grid size and location.
 */
public class Front90Replay {
    private static byte[] colors(String value){
        byte[] b=new byte[value.length()];
        for(int i=0;i<b.length;i++)b[i]=(byte)"WRGYOB".indexOf(value.charAt(i));
        return b;
    }
    public static void main(String[] args)throws Exception{
        byte[] samples=colors("BWWWWYYWW"+"ROBRRYGGW"+"RRGBGGOGY"+
                              "OWWRYYROR"+"OOBYOOYBG"+"OGYRBBBBG");
        FaceAlignment alignment=FaceAlignment.find(3,samples);
        check(alignment.legal.size()==1,"alignment");
        byte[] cube=alignment.legal.get(0).clone();
        int g=Grip.single(Grip.matches(3,cube,colors("OWWRYYROR")));
        check(g>=0,"initial view");
        Puzzle.turn(3,cube,3*Grip.world(g,4)+1); // previous instruction L2
        check(Grip.single(Grip.matches(3,cube,colors("WWWWYYBOR")))==g,"starting face");
        Follow f=new Follow(new Sight(3,cube,3*(g/4)));
        Scan scan=new Scan(3);
        scan.follow=true;
        long t=1000;
        for(int i=0;i<15;i++){
            int[] pixels=FlowCheck.frame(cube,g/4,90*(g&3)-12,128,186,127);
            scan.push(pixels,240,320,.5f,.5f,.68f,t);
            check(!f.frame(scan,pixels,-1,t),"advance during setup");
            t+=33;
        }
        check(f.base.cue==6,"not armed for F");
        int accepted=-1,top=-1,count=0;
        for(int i=10;i<53;i++){
            int[] pixels=ImageIO.read(new File(args[0],"img"+i+".png")).getRGB(0,0,240,320,null,0,240);
            scan.push(pixels,240,320,.5f,.5f,.68f,t);
            int hint=scan.located&&scan.quality==9?SideHint.above(scan,pixels):-1;
            count=hint==top?count+1:1;top=hint;
            if(f.frame(scan,pixels,count>=4?top:-1,t)){
                check(accepted<0&&f.pairGrip<0&&scan.cells[4]==g/4,"duplicate or not frontal");
                accepted=i;
            }
            t+=33;
        }
        check(accepted>=26,"missed or prematurely accepted");
        System.out.printf("PASS recorded F after seeded lock, confirmed once at %.2f s%n",16.2+accepted/30.);
    }
}
