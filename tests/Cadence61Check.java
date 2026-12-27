package dev.cubecoach.vision;

import static dev.cubecoach.vision.SightCheck.*;

/** A camera-rate sweep for a move whose effect cannot be seen on the
 * reference face. Changing the grip alone may never finish the step. */
public final class Cadence61Check {
    private static final int REFERENCE=18,MOVE=3;
    private static final byte[] start=moved(RedCaseCheck.initial(),6),end=moved(start,MOVE);
    private static void test(int hz){
        Follow f=new Follow(new Sight(3,start,MOVE));
        Scan measured=new Scan(3),ui=new Scan(3);
        measured.follow=ui.follow=true;
        int[] flat=frame(start,REFERENCE);
        for(int i=0;i<hz;i++){
            long t=1000+Math.round(i*1000./hz);
            measured.push(flat,240,320,.5f,.5f,.68f,t);
            measured.wide(flat);
            ui.push(flat,240,320,.5f,.5f,.68f,t,measured);
            check(!f.frame(ui,flat,-1,t),"false count on opening");
        }
        check(f.base.cue==Grip.local(REFERENCE,MOVE),"opening cue");
        int flips=0,pairs=0,last=-1,accepted=-1,count=0;
        for(int i=0;i<3*hz;i++){
            double dt=i/(double)hz;
            float a=(float)(dt<1?25+40*dt:dt<2?65-20*(dt-1):45+1.9*Math.sin(dt*25));
            byte[] state=i<2*hz?start:end;
            int[] p=FlankCheck.frame(state,REFERENCE,1,a,(float)(3*Math.cos(5*dt)));
            long t=2000+Math.round(dt*1000);
            measured.push(p,240,320,.5f,.5f,.68f,t);
            if(measured.edge<0)measured.wide(p);
            ui.push(p,240,320,.5f,.5f,.68f,t,measured);
            if(f.frame(ui,p,-1,t)){
                check(i>=2*hz,"counted grip");
                check(f.votes>=4&&t>=4245,"confirmation omitted time or votes");
                accepted=(int)(t-4000);count++;
            }
            if(f.pairGrip>=0&&i<2*hz){
                pairs++;
                if(last>=0&&last!=f.pairGrip)flips++;
                last=f.pairGrip;
                if(f.base.cue>=0)check(f.base.cue==Grip.local(last,MOVE),"wrong local move");
            }
        }
        check(flips<=3&&pairs>=hz*1.6,"unstable grip");
        check(count==1,"missed or repeated move at "+hz+" Hz");
        System.out.println("Camera cadence "+hz+" Hz simulated: "+pairs+"/"+(2*hz)+
            " paired while regripping, "+flips+" reference changes, accepted once after "+accepted+" ms");
    }
    public static void main(String[] args){
        for(int hz:new int[]{15,24,30,60})test(hz);
    }
}
