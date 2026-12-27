package dev.cubecoach.vision;
import java.util.*;
import static dev.cubecoach.vision.SightCheck.*;
/** Replay frames, including real JNI square fitting and Java side fitting. */
public final class NaturalCheck {
    private long now=6000;
    private Scan s;
    private Follow f;
    private Sight b;
    void begin(Sight sight){
        b=sight;f=new Follow(b);s=new Scan(3);s.follow=true;
    }
    int show(int[] p,int n){
        int accepted=0;
        for(int j=0;j<n;j++){
            now+=102;s.push(p,240,320,.5f,.5f,.68f,now);
            if(f.frame(s,p,-1,now))accepted++;
        }
        return accepted;
    }
    String diag(){
        return " phase="+b.phase+" pose="+b.pose+" cue="+b.cue+" edge="+f.edge+" other="+b.other+
            " checking="+f.checking+" grid="+Arrays.toString(s.cells)+" nativeEdge="+s.edge;
    }
    void route(byte[] input,int[] path,int g){
        byte[] a=input.clone();
        int count=0,pivots=0;
        for(int i=0;i<path.length;i++){
            int m=path[i];begin(Sight.start(3,a,path,i));
            check(show(frame(a,g),8)==0,"premature "+i);
            if(b.cue<0&&b.goal>=0){
                System.out.println("pivot at "+i+diag());
                g=b.goal*4;pivots++;check(show(frame(a,g),8)==0,"regrip");
            }
            check(b.cue==Grip.local(g,m),"no cue "+i+diag());
            int edge=f.edge;
            if(Boolean.getBoolean("debug"))System.out.println(i+" "+m+diag());
            Puzzle.turn(3,a,m);
            int steps=show(frame(a,g),8);
            if(steps==0){
                check(edge>=0,"no tilt offered "+i+diag());
                check(b.cue<0||b.cue==Grip.local(g,m)&&b.cue/3!=2,"wrong second cue "+i+diag());
                int[] p=FlankCheck.frame(a,g,edge,27,3);
                steps=show(p,7);count++;
                if(steps==0){
                    Flank side=Flank.read(s,p);
                    System.out.println("fit "+(side==null?"none":side.edge+" "+Arrays.toString(side.front)+Arrays.toString(side.cells)));
                }
            }
            check(steps==1,"lost step "+i+" "+m+diag());
            check(show(frame(a,g),5)==0,"repeat");
        }
        check(Puzzle.complete(3,a),"end state");
        System.out.println("Camera replay turns="+path.length+" full regrips="+pivots+" side checks="+count);
    }
    void evidence(byte[] input){
        // Compare every 2-face projection with an independently rendered grid.
        int proved=0;
        for(int g=0;g<24;g++)for(int edge=0;edge<4;edge++){
            int h=FlankCheck.neighbor(g,edge);
            check(h==Witness.neighbor(g,edge),"adjacent roll");
            Sight step=new Sight(3,input,15);
            Witness w=new Witness();
            byte[] before=FlankCheck.grid(input,g),side=FlankCheck.grid(input,h);
            check(w.read(step,before,side,edge)==Witness.BEFORE,"unchanged");
            for(int m=0;m<18;m++){
                byte[] after=step.tracker.after[m];
                byte[] a=FlankCheck.grid(after,g),b=FlankCheck.grid(after,h);
                int result=w.read(step,a,b,edge);
                check(result==m||result==Witness.BEFORE||result==Witness.TIE,"misidentified");
                if(result==m)proved++;
                byte old=b[4];b[4]=-1;
                check(w.read(step,a,b,edge)<0,"invented center");b[4]=old;
                b[0]=b[5]=-1;
                result=w.read(step,a,b,edge);
                check(result<0||result==m||result==Witness.BEFORE,"unsafe partial");
            }
        }
        check(proved>1400,"insufficient proofs "+proved);
        System.out.println("PASS 96 grip/edge pairs, "+proved+"/1728 single turns uniquely visible");
    }
    void locks(byte[] a)throws Exception{
        int g=20,m=15;
        begin(new Sight(3,a,m));
        int edge=Witness.edge(b,g);
        byte[] end=moved(a,m),reverse=moved(a,17);
        int[] right=FlankCheck.frame(end,g,edge,27,3);
        check(show(right,8)==0,"unarmed pair");
        check(show(frame(a,g),8)==0&&b.cue==6,"front cue");
        check(show(new int[76800],4)==0&&b.cue<0,"covered");
        check(show(frame(end,g),8)==0&&b.cue<0&&f.checking,"repeated front cue");
        check(show(right,2)==0&&show(new int[76800],2)==0&&show(right,2)==0,"split vote");
        now+=900;
        check(show(right,3)==0,"stale vote");
        check(show(right,7)==1,"lost verification");
        begin(new Sight(3,a,m));
        show(frame(a,g),8);
        check(show(frame(a,g+1),8)==0&&f.checking,"whole roll");
        check(show(FlankCheck.frame(a,g+1,edge,27,3),8)==0,"rolling advanced");
        check(show(frame(a,g+1),8)==0&&b.cue==6,"resume after roll"+diag());
        begin(new Sight(3,a,m));show(frame(a,g),8);
        check(show(frame(reverse,g),8)==0&&b.cue<0,"repeated wrong");
        check(show(FlankCheck.frame(reverse,g,edge,27,3),8)==0&&b.other==17&&
              !f.checking&&f.glimpse==edge,"wrong side");
        check(show(frame(reverse,g),8)==0&&b.cue==7&&b.phase==Sight.FIX,"correction");
        check(show(frame(end,g),8)==0&&b.cue<0,"repeated correction"+diag());
        check(show(right,8)==1,"corrected front");
        begin(new Sight(3,a,m));show(frame(a,g),8);
        check(show(frame(a,0),8)==0&&b.cue==0,"fallback regrip");
        check(show(frame(end,0),7)==1,"fallback proof");
        System.out.println("PASS coverage, roll, fresh votes, reverse F, F2 correction and alternate grip");
    }
    void symmetric(byte[] a){
        for(int m:new int[]{3,6,15}){
            int g=4;
            begin(new Sight(3,a,m));
            check(show(frame(a,g),9)==0&&f.orient,"pure face lacks top");
            check(show(FlankCheck.frame(a,g,1,27,3),7)==0,"tilt before turn");
            check(show(frame(a,g),32)==0&&b.cue==Grip.local(g,m),"lost pure reference "+diag());
            byte[] end=moved(a,m);
            int count=show(frame(end,g),8);
            if(count==0)count=show(FlankCheck.frame(end,g,Witness.edge(b,g),27,3),7);
            check(count==1,"solid proof");
        }
        System.out.println("PASS stable orientation across pure-face F/L/R cues");
    }
    void stills(byte[] a,String dir)throws Exception{
        begin(new Sight(3,a,15));
        check(show(photo(dir+"/2.argb"),9)==0,"captured front");
        check(show(photo(dir+"/7.argb"),9)==0,"contradictory side");
        check(show(photo(dir+"/3.argb"),9)==1,"captured adjacent faces"+diag());
        begin(new Sight(3,a,15));show(frame(a,18),8);
        check(show(photo(dir+"/5.argb"),9)==0&&b.other==16,"captured over-turn");
        System.out.println("PASS prior camera crops 2/3/5/7 with new step verifier");
    }
    /** Deliberately include turns that leave the entire face unchanged. */
    static void frontAndBack(){
        Random rng=new Random(702);
        NaturalCheck n=new NaturalCheck();
        int wins=0, safe=0, choices=0,holds=0;
        for(int at=0;at<84;at++){
            byte[] a=at<24?RedCaseCheck.initial():Puzzle.mixed(3,rng);
            int g=at%24,m=Grip.world(g,at%2==0?2:5)*3+at/8%3;
            Sight b=new Sight(3,a,m);
            if(Grip.single(Grip.matches(3,a,view(a,g)))<0)continue;
            int e=Witness.edge(b,g);
            if(e<0)continue;
            n.begin(b);check(n.show(frame(a,g),8)==0,"initial");
            check(b.cue==Grip.local(g,m),"bad first cue");
            choices++;
            int[] image=FlankCheck.frame(a,g,e,25+rng.nextInt(6),rng.nextInt(11)-5);
            check(n.show(image,6)==0,"false unchanged "+at);holds++;
            n.show(frame(a,g),8);
            int different=m-m%3+(m+1)%3;
            int[] alternate=FlankCheck.frame(moved(a,different),g,e,25+rng.nextInt(6),rng.nextInt(11)-5);
            check(n.show(alternate,6)==0,"counted alternate turn "+at);
            check(b.other<0||b.other==different,"wrong alternative "+at);
            if(b.other==different)safe++;
            n.begin(new Sight(3,a,m));n.show(frame(a,g),8);
            byte[] end=moved(a,m);
            check(n.show(frame(end,g),8)==0,"blind count");
            int q=n.show(FlankCheck.frame(end,g,e,25+rng.nextInt(6),rng.nextInt(11)-5),6);
            if(q==1)wins++;
        }
        check(choices==80&&wins>=76&&safe>=71,"F/B coverage");
        System.out.println("PASS "+choices+" measurable F/B views, "+wins+" correct, "+
            holds+" unchanged and "+choices+" wrong moves held, "+safe+" alternates identified");
    }
    public static void main(String[] args)throws Exception{
        NaturalCheck t=new NaturalCheck();byte[] start=RedCaseCheck.initial();
        int[][] bank=new int[6][];
        int[] original=Grip.compare(3,start,Puzzle.solve(3,start),bank);
        int[] route=Comfort.choose(start,original,bank,4);
        t.evidence(start);t.locks(start);t.symmetric(start);
        if(args.length>0)t.stills(start,args[0]);
        t.route(start,route,18);t.route(start,original,18);frontAndBack();
    }
}
