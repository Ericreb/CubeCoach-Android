package dev.cubecoach.vision;

import static dev.cubecoach.vision.Guidance10Check.*;
import static dev.cubecoach.vision.SightCheck.*;

/** Frozen face labels and route. The gaps and timings below are synthetic.
 * This tests the live decision logic independently of the video decoder. */
public final class Recorded11Check {
    private static byte[] read(String codes){
        byte[] data=new byte[codes.length()];
        for(int i=0;i<data.length;i++)data[i]=(byte)"WRGYOB".indexOf(codes.charAt(i));
        return data;
    }
    private static void recording(){
        byte[] raw=read("WBORWRBBG"+"BWWYRBOOG"+"RBWYGWYGR"+"ROWOYGBRR"+"GOBGOYYWO"+"OYYGBRYWG");
        FaceAlignment result=FaceAlignment.find(3,raw);
        check(result.legal.size()==1,"test faces no longer have one alignment");
        byte[] physical=result.legal.get(0).clone();
        int[] plan={15,3,12,8,4,16,13,2,7,10,16,13,1,4,9};
        int g=Grip.single(Grip.matches(3,physical,read("WBORWRBBG")));
        int pivots=0;
        for(int i=0;i<plan.length;i++){
            Replay r=new Replay(Sight.start(3,physical,plan,i));
            for(int pivot=0;pivot<2;pivot++){
                if(pivot==0)clearView(r,new Scan(3),38,false);
                clearView(r,flat(physical,g),22,i==11&&pivot==0);
                check(r.accepted==0,"counted a regrip");
                if(r.shown>=0)break;
                check(i==11&&g==6&&r.ui.phase==Guidance.SWITCH&&!r.ui.checkingTurn(),"unexpected pre-turn change "+i);
                g=Witness.neighbor(g,r.ui.edge);pivots++;
                check(g/4==2,"expected a green witness");
            }
            check(r.shown>=0&&r.shown==Grip.local(g,plan[i]),"instruction "+i);
            if(i==4)check(r.shown==1,"at 29s, U2");
            if(i==8)check(r.shown==4,"at 48s, R2");
            if(i==9)check(r.shown==1,"at 52s, U2");
            physical=moved(physical,Grip.world(g,r.shown/3)*3+r.shown%3);
            clearView(r,new Scan(3),30,false);
            clearView(r,flat(physical,g),26,i==7);
            if(i==7){
                check(r.accepted==0&&r.ui.phase==Guidance.SWITCH&&r.ui.checkingTurn(),"front twist needs evidence");
                g=Witness.neighbor(g,r.ui.edge);pivots++;
                check(g/4==1,"expected a red witness");
                clearView(r,flat(physical,g),19,false);
            }
            check(r.accepted==1,"not counted exactly once "+i);
        }
        check(Puzzle.complete(3,physical)&&pivots==2,"did not solve with two pivots");
        System.out.println("PASS transcribed 15-step route with simulated gaps, two regrips (white / red / green)");
    }
    private static void clearView(Replay p,Scan image,int frames,boolean allowSwitch){
        for(int i=0;i<frames&&p.accepted==0;i++){
            p.show(image,1);
            if(!allowSwitch)check(p.ui.phase!=Guidance.SWITCH&&p.ui.center<0,
                    "transient pivot "+p.b.move+" at frame "+i);
        }
    }
    private static void tied(){
        // Two different changed faces support both U and U2. A different
        // neighbor rules out U2 even though that neighbor alone is unchanged.
        byte[] start={4,1,5,2,4,0,5,5,4,0,5,0,3,1,1,4,2,3,2,1,2,3,0,3};
        Replay p=new Replay(new Sight(2,start,0));
        p.show(flat(start,5),24);
        check(p.shown>=0,"initial pocket cue");
        byte[] end=moved(start,0);
        p.show(flat(end,5),29);
        check(p.ui.phase==Guidance.SWITCH&&p.accepted==0,"missing tie evidence");
        p.show(flat(end,Witness.neighbor(5,p.ui.edge)),25);
        check(p.accepted==1,"did not separate U/U2");

        byte[] symmetric={2,2,1,1,5,3,2,0,0,3,3,0,4,4,5,5,0,5,3,2,1,1,4,4};
        Replay q=new Replay(new Sight(2,symmetric,6));
        q.show(flat(symmetric,6),20);
        check(q.shown>=0,"initial symmetric cue");
        clearView(q,flat(moved(symmetric,6),6),45,false);
        check(q.accepted==0&&q.ui.indistinguishable,"must not count or chase an indistinguishable view");
        System.out.println("PASS useful second view and genuinely indistinguishable 2x2 alternatives");
    }
    public static void main(String[] args){recording();tied();}
}
