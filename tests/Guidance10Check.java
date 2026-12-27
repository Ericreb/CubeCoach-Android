package dev.cubecoach.vision;

import java.util.Arrays;
import java.util.Random;
import static dev.cubecoach.vision.SightCheck.*;

/** Drives the same offer/confirm gate used in Practice with ideal grids.
 * Distinguish physical changes from the 24 camera orientations explicitly. */
public final class Guidance10Check {
    static Scan flat(byte[] cube,int g){
        int n=cube.length==54?3:2;
        Scan s=new Scan(n);
        s.seen=s.quality=n*n;s.located=s.aligned=s.stable=true;
        s.side=140;s.x=50;s.y=90;s.w=240;s.h=320;
        System.arraycopy(view(cube,g),0,s.cells,0,s.seen);
        s.solid=s.solidGrid=true;
        for(byte c:s.cells)if(c!=s.cells[0])s.solid=s.solidGrid=false;
        return s;
    }
    static final class Replay {
        final Guidance ui=new Guidance();
        final Follow f;
        final Sight b;
        int shown=-1,accepted;
        long t=1200;
        Replay(Sight step){b=step;f=new Follow(b);}
        void show(Scan image,int frames){
            for(int k=0;k<frames;k++){
                t+=60;
                if(ui.frame(f,image,null,-1,t)){accepted++;shown=-1;continue;}
                shown=ui.present(f,image,b.cue,b.pose,false,false,t);
                check(shown<15,"visible rear");
                check(shown<0||ui.phase==Guidance.NONE,"two instructions");
                check(accepted<=1,"duplicate acceptance");
            }
        }
    }
    static void views(){
        byte[] cube=Puzzle.mixed(3,new Random(217));
        int count=0,verified=0,offRoute=0;
        for(int g=0;g<24;g++)for(int amount=0;amount<3;amount++){
            int m=Grip.world(g,5)*3+amount;
            byte[] end=moved(cube,m);
            for(int variant=0;variant<5;variant++){
                Replay p=new Replay(new Sight(3,cube,m));
                p.show(flat(cube,g),20);
                check(p.ui.phase==Guidance.SWITCH&&p.shown<0&&!p.ui.offered,"no pivot "+g+" "+m);
                int target=p.ui.edge;
                check(p.ui.center==Witness.neighbor(g,target)/4,"wrong color");
                check(!p.b.tracker.armed&&p.accepted==0,"premature count");
                p.show(new Scan(3),8);
                check(p.ui.edge==target&&p.ui.phase==Guidance.SWITCH,"lost direction");
                p.show(flat(cube,g),15);
                check(p.ui.edge==target&&p.accepted==0,"jitter");
                int e=variant==0?target:variant-1;
                int h=Witness.neighbor(g,e);
                p.show(flat(cube,h),15);
                check(p.accepted==0&&Arrays.equals(p.b.tracker.state,cube),"regrip changed state");
                check(p.shown==3*new int[]{0,1,3,4}[e]+amount,
                      "bad strip "+g+" "+amount+" edge "+e+" got "+p.shown+" "+p.b.score[h/4]);
                check(Grip.world(h,p.shown/3)*3+p.shown%3==m,"wrong world move");
                check(p.ui.offered&&p.ui.phase==Guidance.NONE,"stale pivot");
                if(e!=target)offRoute++;
                p.show(flat(end,h),18);
                if(p.b.score[h/4]>=140){
                    check(p.accepted==1,"strong side not counted "+g+" "+m+" "+h);
                    verified++;
                }
                count++;
            }
            Replay guard=new Replay(new Sight(3,cube,m));
            guard.show(flat(cube,g),17);
            guard.show(flat(end,Witness.neighbor(g,guard.ui.edge)),10);
            check(guard.accepted==0,"accepted without a visible instruction");
        }
        System.out.println("PASS "+count+" rear regrips, "+offRoute+" alternate grips, "+verified+" strong side confirmations");
    }
    static void proof(){
        byte[] start=Puzzle.mixed(3,new Random(233));
        int checks=0;
        for(int g=0;g<24;g++){
            int move=g/4*3;
            Replay p=new Replay(new Sight(3,start,move));
            p.show(flat(start,g),17);
            check(p.shown==6,"missing F "+g);
            byte[] end=moved(start,move);
            p.show(flat(end,g),11);
            check(p.accepted==0&&p.ui.phase==Guidance.WAIT,"premature instruction");
            p.show(flat(end,g),16);
            check(p.ui.phase==Guidance.SWITCH&&p.shown<0,"missing verification regrip");
            int h=Witness.neighbor(g,p.ui.edge);
            check(p.ui.center<0||p.ui.center==h/4,"wrong verification hint");
            p.show(flat(end,h),18);
            check(p.accepted==1,"adjacent proof failed");
            checks++;
        }
        System.out.println("PASS "+checks+" delayed front verification regrips");
    }
    static void symmetric(){
        for(int m=0;m<18;m++){
            byte[] cube=moved(Puzzle.clean(3),Puzzle.inverse(m));
            int g=4*((m/3+3)%6);
            Replay p=new Replay(new Sight(3,cube,m));
            p.show(flat(cube,g),23);
            check(p.ui.phase==Guidance.SWITCH&&p.ui.center==-1,"guessed center on solid");
            int h=Witness.neighbor(g,p.ui.edge);
            p.show(flat(cube,h),15);
            check(p.shown==Grip.local(h,m)&&p.accepted==0,"no arrow on adjacent face");
            p.show(flat(Puzzle.clean(3),h),18);
            check(p.accepted==1,"last turn");
        }
        System.out.println("PASS 18 one-turn finishes starting opposite a solid face");
    }
    public static void main(String[] args){
        views();proof();symmetric();
    }
}
