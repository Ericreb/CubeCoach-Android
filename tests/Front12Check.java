package dev.cubecoach.vision;

import static dev.cubecoach.vision.SightCheck.*;
import java.util.Random;

/** Replay a small out-and-back tilt through real Scan and Follow. Deliberately
 * remove only the grid lock. Supply synthetic per-frame flow to isolate
 * safe cue recovery from true loss of pose, roll and disconnection. */
public final class Front12Check {
    private static void hold(int move,int mode){
        byte[] state=Puzzle.mixed(3,new Random(90));
        int g=8;
        Follow f=new Follow(new Sight(3,state,move));
        Scan scan=new Scan(3);scan.follow=true;
        Guidance ui=new Guidance();
        Optics o=new Optics();
        int[] before=FlowCheck.frame(state,g/4,0,120,160,150);
        int[] end=mode==4?FlowCheck.frame(state,g/4,180,120,160,150):before;
        int[] blank=new int[240*320];
        int shown=-1;
        boolean switchSeen=false,repeated=false;
        for(int i=-20;i<72;i++){
            if(i==0)check(ui.offered&&shown==move,"no initial front cue");
            long now=2000+i*33+(mode==3&&i>=10?460:0);
            boolean gap=i>=0&&i<25;
            int[] p=i<0?before:gap?blank:end;
            scan.push(p,240,320,.5f,.5f,.68f,now);
            o.points=mode==1&&gap?0:20;
            o.delta[6]=.85f;
            o.delta[2]=gap?(mode==2?.07f:(i<12?.006f:-.006f)):0;
            scan.optics=o;
            check(!ui.frame(f,scan,p,-1,now),"tilt or roll counted");
            shown=ui.present(f,scan,f.base.cue,f.base.pose,false,f.heldCue>=0,now);
            if(i>=25){
                switchSeen|=ui.phase==Guidance.SWITCH;
                repeated|=shown>=0;
            }
        }
        if(mode==0)check(shown==move&&!switchSeen,"did not restore after tilt");
        else check(!repeated&&switchSeen,"restored on ambiguous interruption "+mode);
    }

    public static void main(String[] args){
        for(int move=6;move<=8;move++)for(int mode=0;mode<5;mode++)hold(move,mode);
        System.out.println("PASS 15 F/F2/F' tilt, no flow, axial movement, dropped frames and different end patterns");
        Front90Check.halves();
    }
}
