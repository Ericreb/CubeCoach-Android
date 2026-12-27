package dev.cubecoach.vision;
import static dev.cubecoach.vision.Guidance10Check.*;
import static dev.cubecoach.vision.SightCheck.*;
import java.util.Random;
public final class FreeStress {
    static int controls, attempts, valid, wait, offHint;
    static long earliest=Long.MAX_VALUE,latest=0;
    public static void main(String[] args) {
        Random random=new Random(130127);
        for(int sample=0; sample<60; sample++){
            byte[] start=Puzzle.mixed(3,random);
            check(Puzzle.check(3,start)==0,"invalid generated cube");
            for(int g=0;g<24;g++)for(int q=0;q<3;q++){
                int m=3*(g/4)+q;byte[] end=moved(start,m);
                if(Grip.single(Grip.matches(3,end,view(end,g)))!=g)continue;
                for(int mode=0;mode<3;mode++){
                    int f=m/3;
                    int bad=3*f+((q+1)%3);
                    byte[] live=mode==0?end:mode==1?start:moved(start,bad);
                    Replay p=new Replay(new Sight(3,start,m));
                    p.show(flat(start,g),15);
                    if(!p.ui.offered)continue;
                    check(p.shown==6+q,"unexpected initial cue");
                    p.show(new Scan(3),4);
                    Scan a=flat(end,g);a.stable=false;a.evidence=90;
                    // The wrong-turn control rolls the entire cube to produce the same
                    // front pattern and finally exposes the actual, incorrect side.
                    int first=-1;
                    for(int j=0;j<24;j++){
                        p.show(a,1);
                        if(p.ui.checkingTurn()&&first<0)first=(j+1)*60;
                    }
                    check(p.accepted==0,"counted roll");
                    if(first>0){earliest=Math.min(earliest,first);latest=Math.max(latest,first);}
                    else wait++;
                    int h=Witness.neighbor(g,random.nextInt(4));
                    int roll=random.nextInt(4);
                    h=h/4*4+roll;
                    boolean strong=p.b.score[h/4]>=140;
                    boolean off=p.ui.edge<0||Witness.neighbor(g,p.ui.edge)/4!=h/4;
                    p.show(new Scan(3),random.nextInt(14)+1);
                    p.show(flat(live,h),18);
                    if(mode==0){
                        attempts++;
                        if(strong){
                            check(p.accepted==1,"missed clear alternate");
                            valid++;
                            if(off)offHint++;
                        }
                    }else{
                        check(p.accepted==0,"false acceptance on control");
                        controls++;
                        for(int j=0;j<4;j++){
                            p.show(flat(live,random.nextInt(24)),18);
                            check(p.accepted==0,"false acceptance after regrip");
                        }
                    }
                }
            }
        }
        System.out.println("PASS "+attempts+" turned trials, "+valid+" clear side confirmations, "+offHint+" unrequested directions, "+controls+" no-turn/wrong-turn controls with four extra regrips each, "+wait+" missing requests, request after "+earliest+"–"+latest+" ms");
    }
}
