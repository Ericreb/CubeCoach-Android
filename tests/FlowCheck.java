package dev.cubecoach.vision;

import java.util.*;

/** Stateless photos are not enough: feed ordered samples through the same
 * native follow call, temporal gate and pose book-keeping as the camera. */
public final class FlowCheck {
    static final int W=240,H=320;
    static final int[] COLOR={0xf0f0ee,0xe22037,0x19bf65,0xfcd122,0xe46415,0x214fcf};
    static void require(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private final Scan scan=new Scan(3);
    private final ScanPose pose=new ScanPose(3);
    private final byte[] state=new byte[54];
    private byte[] last;
    private int requested=2,saves;
    private long time=2500,savedAt;
    FlowCheck(){
        scan.follow=true;
        Arrays.fill(state,(byte)-1);
        for(int f=0;f<6;f++)state[9*f+4]=(byte)f;
    }
    static int[] frame(byte[] real,int face,int degrees,int cx,int cy,int side){
        int[] image=new int[W*H];
        double c=Math.cos(Math.toRadians(degrees)),s=Math.sin(Math.toRadians(degrees));
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            double a=(c*(x-cx)+s*(y-cy))*3/side+1.5;
            double b=(c*(y-cy)-s*(x-cx))*3/side+1.5;
            int rgb=0x503322;
            if(a>=0&&a<3&&b>=0&&b<3){
                int col=(int)a,row=(int)b;
                double u=Math.max(0,Math.abs(a-col-.5)-.37);
                double v=Math.max(0,Math.abs(b-row-.5)-.37);
                rgb=u*u+v*v>.013?0x111416:COLOR[real[face*9+row*3+col]];
            }
            image[y*W+x]=0xff000000|rgb;
        }
        return image;
    }
    void send(int[] image,int expected){
        time+=115;
        scan.push(image,W,H,.5f,.5f,.68f,time);
        int f=pose.observed(scan,state,requested);
        boolean found=pose.update(scan,state,f);
        if(!found||!scan.stable||!scan.mayAutoSave(state,f,last)||time-savedAt<=700)return;
        require(f==expected,"Unexpected capture "+f+" instead of "+expected);
        require(scan.located,"Capture required fixed-grid fallback");
        byte[] photo=ScanPose.canonical(3,scan.cells,pose.turns);
        require(!Arrays.equals(photo,last),"Duplicate capture");
        System.arraycopy(photo,0,state,9*f,9);
        last=photo;saves++;savedAt=time;
        requested=scan.next(state,f);
        scan.reset();
    }
    void series(byte[] target,Random rng){
        ArrayList<Integer> faces=new ArrayList<>(Arrays.asList(0,1,2,3,4,5));
        Collections.shuffle(faces,rng);
        int[] empty=new int[W*H];
        for(int i=0;i<6;i++){
            Arrays.fill(empty,(i%2==0)?0xff151516:0xffdadada);
            for(int j=0;j<10;j++)send(empty,-1);
            require(saves==i,"Captured blank background");
            int face=faces.get(i),angle=90*rng.nextInt(4)+rng.nextInt(47)-23;
            int cx=104+rng.nextInt(33),cy=138+rng.nextInt(45),side=126+rng.nextInt(28);
            int[] one=frame(target,face,angle,cx,cy,side);
            int[] two=frame(target,face,angle,cx+1,cy-1,side);
            for(int j=0;j<10;j++)send((j&1)==0?one:two,face);
            require(saves==i+1,"Missed face "+face+" angle "+angle+" at "+cx+","+cy+" side "+side);
            int[] repeated=frame(target,face,angle+90,cx-2,cy+2,side);
            for(int j=0;j<10;j++)send(repeated,-1);
            require(saves==i+1&&pose.face==face&&pose.matching,"Revisit not recognized");
        }
    }
    public static void main(String[] args){
        Random rng=new Random(407);
        int total=16,unique=0,changed=0;
        for(int k=0;k<total;k++){
            FlowCheck test=new FlowCheck();
            byte[] actual=Puzzle.mixed(3,rng);
            test.series(actual,rng);
            FaceAlignment result=FaceAlignment.find(3,test.state);
            require(result.legal.size()==1,"Missing or ambiguous reconstruction on trial "+k);
            byte[] replay=result.legal.get(0).clone();
            require(Arrays.equals(replay,actual),"Original state missing on trial "+k);
            if(!Arrays.equals(actual,test.state))changed++;
            unique++;
            for(int m:Puzzle.solve(3,replay)){require(m>=0,"No solution");Puzzle.turn(3,replay,m);}
            require(Puzzle.complete(3,replay),"Failed replay");
        }
        System.out.println("PASS 3x3 video flow: "+total+" cubes, "+6*total+
            " automatic captures, "+6*total+" sideways duplicates and "+6*total+
            " blank runs rejected, "+changed+" needed alignment, "+unique+" unique legal reconstructions");
    }
}
