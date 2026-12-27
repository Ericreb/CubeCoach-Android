package dev.cubecoach.vision;

import java.util.Random;
import static dev.cubecoach.vision.SightCheck.*;
import static dev.cubecoach.vision.Guidance10Check.*;

/** A user who can show a full face but never supplies a simultaneous
 * second face or any intermediate frames of an actual twist. The only
 * inputs are settled sticker grids, including grids after a blue arrow. */
public final class Flat10Check {
    private static int next(Replay p,int g){
        if(p.ui.phase==Guidance.SWITCH){
            check(p.ui.edge>=0&&p.ui.edge<4,"invalid regrip direction");
            return Witness.neighbor(g,p.ui.edge);
        }
        check(p.ui.center>=0,"no usable direction or center");
        return p.ui.center*4;
    }
    private static void solve(byte[] input,int[] path,int g){
        int n=input.length==54?3:2,pre=0,post=0;
        byte[] physical=input.clone(),model=input;
        for(int i=0;i<path.length;i++){
            Replay p=new Replay(Sight.start(n,model,path,i));
            p.show(flat(physical,g),41);
            check(p.accepted==0,"counted initial grip");
            for(int j=0;p.shown<0&&j<3;j++){
                g=next(p,g);pre++;
                p.show(flat(physical,g),41);
                check(p.accepted==0,"counted whole-cube change");
            }
            check(p.shown>=0&&p.shown<15,"no visible turn at step "+i);
            physical=moved(physical,3*Grip.world(g,p.shown/3)+p.shown%3);
            model=moved(model,path[i]);
            p.show(flat(physical,g),41);
            for(int j=0;p.accepted==0&&j<3;j++){
                g=next(p,g);post++;
                p.show(flat(physical,g),41);
            }
            check(p.accepted==1,"confirmation at step "+i);
        }
        check(Puzzle.complete(n,physical),"actual arrow sequence did not solve");
        if(input==recorded)System.out.println("PASS recorded sticker layout, "+path.length+
                " turns, "+pre+" pre-turn regrips and "+post+" post-turn checks");
    }
    private static byte[] recorded;
    private static byte[] read(String codes){
        byte[] b=new byte[codes.length()];
        for(int i=0;i<b.length;i++)b[i]=(byte)"WRGYOB".indexOf(codes.charAt(i));
        return b;
    }
    private static void recording(){
        // Manually transcribed six thumbnails. No frames from the recording
        // are used for pose estimation or camera recognition in this test.
        byte[] raw=read("YYYOWOBBO"+"GGRRRRGGR"+"RYWYGWWBR"+"GGBOYRBYO"+"GOYWOBOWW"+"BBWRBWYGO");
        FaceAlignment a=FaceAlignment.find(3,raw);
        check(a.legal.size()==1,"expected one legal alignment");
        recorded=a.legal.get(0);
        int[][] bank=new int[24][];
        int[] best=Grip.compare(3,recorded,Puzzle.solve(3,recorded),bank);
        int g=Grip.single(Grip.matches(3,recorded,read("BBWRBWYGO")));
        check(g>=0&&g/4==5,"missing blue grip");
        solve(recorded,Comfort.starts(recorded,best,bank)[5],g);
    }
    private static void negatives(int n){
        Random r=new Random(981+n);
        int total=0;
        for(int i=0;i<5;i++){
            byte[] c=Puzzle.mixed(n,r);
            for(int m=0;m<18;m++)for(int w=-1;w<18;w++){
                if(m==w||n==2&&w>=0&&w%9==m%9)continue;
                byte[] other=w<0?c:moved(c,w);
                Sight step=new Sight(n,c,m);
                step.tracker.armed=true;
                for(int f=0;f<6;f++){
                    int g=4*f+r.nextInt(4);
                    check(!step.read(view(other,g),-1,false,1000+f*400),
                            "wrong turn accepted n="+n+" expected="+m+" got="+w);
                }
                total++;
            }
        }
        System.out.println("PASS "+total+" "+n+"x"+n+" no-turn / wrong-turn sequences");
    }
    public static void main(String[] args){
        recording();
        int count=args.length>0?Integer.parseInt(args[0]):4;
        for(int n=2;n<=3;n++){
            negatives(n);
            Random r=new Random(1090);
            int turns=0;
            for(int i=0;i<count;i++){
                byte[] c=Puzzle.mixed(n,r);
                int[] path=Puzzle.solve(n,c);
                for(int f=0;f<6;f++)solve(c,path,4*f+r.nextInt(4));
                turns+=6*path.length;
            }
            System.out.println("PASS "+(count*6)+" "+n+"x"+n+" flat-only solves, "+turns+" turns");
        }
    }
}
