package dev.cubecoach.vision;

import java.util.Random;
import static dev.cubecoach.vision.Guidance10Check.*;
import static dev.cubecoach.vision.SightCheck.*;

/** Front-camera regrip after an ambiguous motion. A stable pattern with
 * changing exposure is reason to offer a better view, never to count. */
public final class Free13Check {
    public static void main(String[] args){
        byte[] start=Puzzle.mixed(3,new Random(217));
        int passes=0,returned=0;
        for(int g=0;g<24;g++)for(int amt=0;amt<3;amt++){
            int m=3*(g/4)+amt;
            byte[] end=moved(start,m);
            if(Grip.single(Grip.matches(3,end,view(end,g)))!=g)continue;
            for(int k=0;k<4;k++){
                Replay p=new Replay(new Sight(3,start,m));
                p.show(flat(start,g),15);
                if(!p.ui.offered)continue;
                p.show(new Scan(3),4);
                Scan b=flat(end,g); b.stable=false;b.evidence=90;
                p.show(b,24);
                check(p.accepted==0,"roll alone counted");
                check(p.ui.checkingTurn(),"no guidance after stable pattern "+g+"/"+m);
                int h=Witness.neighbor(g,k);
                if(p.b.score[h/4]<140||p.ui.center==h/4)continue;
                p.show(flat(end,h),15);
                check(p.accepted==1,"non-suggested neighbor rejected");
                passes++;
                Replay q=new Replay(new Sight(3,start,m));
                q.show(flat(start,g),15);
                q.show(b,24);
                q.show(flat(start,h),15);
                check(q.accepted==0,"changed grip counted as turn");
                check(q.shown==Grip.local(h,m),"no usable cue on valid regrip");
                returned++;
            }
        }
        check(passes>60&&returned==passes,"inadequate coverage");
        System.out.println("PASS alternate neighbors "+passes+" and "+returned+" no-turn controls");
    }
}
