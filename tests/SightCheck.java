package dev.cubecoach.vision;

import java.nio.*;
import java.nio.file.*;
import java.util.*;
import static dev.cubecoach.vision.Sight.*;

/** Exercise actual cue selection, not only the solver's one-step recognizer.
 * Test paths may optionally point at locally held camera cutouts (BGRA). */
public final class SightCheck {
    static void check(boolean pass,String msg){if(!pass)throw new AssertionError(msg);}
    static byte[] view(byte[] s,int g){
        int n=s.length==54?3:2;
        byte[] out=new byte[n*n];
        for(int i=0;i<out.length;i++)out[LiveGeometry.screenIndex(n,i,g)]=s[g/4*out.length+i];
        return out;
    }
    static int[] photo(String path)throws Exception{
        int[] out=new int[240*320];
        ByteBuffer.wrap(Files.readAllBytes(Paths.get(path))).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(out);
        return out;
    }
    private long now=5000;
    final Scan scan=new Scan(3);
    SightCheck(){scan.follow=true;}
    int show(Sight a,int[] p,int frames){
        int advances=0;
        for(int k=0;k<frames;k++){
            now+=102;scan.push(p,240,320,.5f,.5f,.68f,now);
            if(a.frame(scan,p,-1,now))advances++;
        }
        return advances;
    }
    static int[] frame(byte[] s,int g){return FlowCheck.frame(s,g/4,(g&3)*90,120,160,150);}
    static byte[] moved(byte[] s,int m){byte[] q=s.clone();Puzzle.turn(s.length==54?3:2,q,m);return q;}
    void field(String[] args)throws Exception{
        byte[] start=RedCaseCheck.initial(),after=moved(start,15);
        Sight a=new Sight(3,start,15);
        check(show(a,frame(start,18),8)==0&&a.phase==PIVOT&&a.goal==0&&a.cue<0,"invisible orange R");
        check(show(a,new int[76800],22)==0&&a.goal==0&&a.cue<0,"lost target on camera gap");
        check(show(a,frame(start,20),8)==0&&a.goal==0&&a.cue<0,"unsafe blue F");
        check(show(a,frame(start,0),8)==0&&a.cue==0,"white U");
        check(show(a,frame(after,0),2)==0&&a.cue<0,"brief expected flash");
        check(show(a,frame(start,0),6)==0&&a.cue==0,"absence of a move");
        check(show(a,frame(after,0),9)==1,"one count per step");
        a=new Sight(3,start,15);a.read(view(start,20),-1,false,now);
        check(!a.pair(view(after,22),view(after,6),3),"accepted wrong adjacency");
        check(a.pair(view(after,22),view(after,6),1),"red neighbor confirms");
        FaceAlignment pending=FaceAlignment.find(3,null);
        pending.legal.add(after);pending.legal.add(start);
        check(Sight.distinguish(pending,view(after,22),view(after,6),1)==after,"two-face alignment");
        pending.twisted.add(after.clone());
        check(Sight.distinguish(pending,view(after,22),view(after,6),1)==null,"non-unique pair");
        a=new Sight(3,start,15);
        check(!a.pair(view(after,22),view(after,6),1),"unarmed pair");
        if(args.length==0)return;
        String dir=args[0]+"/";
        check(show(a,photo(dir+"2.argb"),8)==0&&a.goal==0,"shot 2 ambiguity");
        check(show(a,photo(dir+"7.argb"),8)==0,"shot 7 mismatch");
        check(show(a,photo(dir+"3.argb"),9)==1,"shot 3 neighbor pair");
        a=new Sight(3,start,15);
        show(a,frame(start,18),8);
        check(show(a,photo(dir+"5.argb"),8)==0&&a.other==16&&a.goal==0,"shot 5 over-rotation");
        check(show(a,frame(moved(start,16),0),8)==0&&a.cue==2,"correction U'");
        check(show(a,frame(after,0),8)==1,"correction failed");
        System.out.println("PASS camera cutouts 2 / 3 / 5 / 7; one verified pair, one correction and no blind advance");
    }
    void route(){
        byte[] s=RedCaseCheck.initial();
        int[] solution=Grip.compare(3,s,Puzzle.solve(3,s),new int[6][]);
        int grip=18,regrips=0;
        for(int i=0;i<solution.length;i++){
            int m=solution[i];
            Sight a=Sight.start(3,s,solution,i);
            check(show(a,frame(s,grip),8)==0,"repeated frame advanced");
            if(a.cue<0){
                check(a.goal>=0,"no target "+i);grip=4*a.goal+(i%4);regrips++;
                check(show(a,frame(s,grip),8)==0,"changed on whole turn");
            }
            check(a.cue>=0&&a.cue/3%3!=2,"unusable cue #"+i+" phase "+a.phase+" goal "+a.goal);
            int actual=Grip.world(grip,a.cue/3)*3+a.cue%3;
            check(actual==m||i+2==solution.length&&actual==solution[i+1],"wrong arrow");
            check(show(a,new int[76800],3)==0&&a.cue==-1,"hand occlusion");
            Puzzle.turn(3,s,m);
            check(show(a,frame(s,grip),10)==1,"failed same-face confirmation #"+i+" "+a.phase);
        }
        check(Puzzle.complete(3,s),"field case not solved");
        System.out.println("PASS full field route via pixels, "+solution.length+" verified steps, "+regrips+" required regrips");
    }
    void symmetric(){
        for(int m=1;m<9;m+=3)for(int g=0;g<24;g++){
            if(g/4%3==m/3)continue;
            byte[] s=moved(moved(Puzzle.clean(3),m),m+9);
            Sight a=new Sight(3,s,m,m+9);
            check(!a.read(view(s,g),-1,false,now)&&a.cue>=0,"symmetric cue");
            int real=Grip.world(g,a.cue/3)*3+a.cue%3;
            byte[] actual=moved(s,real);
            check(a.read(view(actual,g),-1,false,now),"first half of pair");
            Sight b=new Sight(3,a.tracker.after[m],m+9);
            check(!b.read(view(actual,g),-1,false,now)&&b.cue>=0,"last cue");
            int last=Grip.world(g,b.cue/3)*3+b.cue%3;
            check(Puzzle.complete(3,moved(actual,last)),"pair physically incorrect");
        }
    }
    void matrix(){
        Random rand=new Random(51);int cues=0,corrective=0;
        for(int n:new int[]{2,3})for(int k=0;k<15;k++){
            byte[] s=Puzzle.mixed(n,rand);
            for(int m=0;m<18;m++)for(int g=0;g<24;g++){
                Sight a=new Sight(n,s,m);
                check(!a.read(view(s,g),-1,false,now),"regrip");
                if(a.cue<0)continue;
                check(a.cue/3%3!=2&&a.cue==Grip.local(a.pose,m),"bad arrow");
                for(int h=0;h<24;h++)check(!a.read(view(s,h),-1,false,now),"false positive");
                a.read(view(s,g),-1,false,now);
                if(a.score[g/4]%100>=40){
                    check(a.read(view(moved(s,m),g),-1,false,now),"unverifiable cue");cues++;
                }
                if(n!=3)continue;
                for(int j=0;j<3;j++){
                    int y=m/3*3+j;if(y==m)continue;
                    Sight b=new Sight(n,s,m);
                    b.read(view(s,g),-1,false,now);
                    byte[] actual=moved(s,y);
                    check(!b.read(view(actual,g),-1,false,now),"wrong move accepted");
                    if(b.phase==FIX){
                        int real=3*Grip.world(g,b.cue/3)+b.cue%3;
                        check(Arrays.equals(moved(actual,real),moved(s,m)),"wrong correction");corrective++;
                    }
                }
            }
        }
        System.out.println("PASS both sizes, "+cues+" unique projected cues, "+corrective+" tested corrective arrows and 48 symmetric endings");
    }
    public static void main(String[] args)throws Exception{
        SightCheck c=new SightCheck();
        c.field(args);c.route();c.symmetric();c.matrix();
    }
}
