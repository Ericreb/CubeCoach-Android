package dev.cubecoach.vision;

import java.util.*;

public final class PoseCheck {
    private static void require(boolean ok){if(!ok)throw new AssertionError();}
    private static void image(Scan s,byte[] from,int f,int turns){
        int n=s.n;
        for(int i=0;i<n*n;i++){
            int j=i;
            for(int k=0;k<turns;k++)j=j%n*n+n-1-j/n;
            s.cells[j]=from[f*n*n+i];
        }
        s.aligned=true;s.quality=n*n;
    }
    public static void main(String[] args){
        Random r=new Random(143332);
        for(int f=0;f<6;f++)for(int i=0;i<4;i++){
            int up=ScanPose.above(f,i);
            for(int g=0;g<6;g++)if(g!=f && (f+3)%6!=g){
                int actual=ScanPose.above(g,ScanPose.predict(f,i,g));
                require(actual==(up==g?(f+3)%6:(up+3)%6==g?f:up));
            }
        }
        for(int test=0;test<200;test++){
            byte[] cube=Puzzle.mixed(3,r),recorded=new byte[54];
            Arrays.fill(recorded,(byte)-1);
            Scan s=new Scan(3);
            ScanPose p=new ScanPose(3);
            List<Integer> order=new ArrayList<>(Arrays.asList(2,1,5,4,0,3));
            Collections.shuffle(order,r);
            for(int f:order){
                image(s,cube,f,r.nextInt(4));
                int observed=p.observed(s,recorded,5);
                require(observed==f);
                require(!p.update(s,recorded,f)); // do not switch on a single noisy frame
                require(p.update(s,recorded,f)&&p.face==f);
                System.arraycopy(ScanPose.canonical(3,s.cells,p.turns),0,recorded,9*f,9);
                for(int roll=0;roll<4;roll++){
                    image(s,cube,f,roll);
                    require(p.update(s,recorded,f)&&p.matching);
                    require(Arrays.equals(ScanPose.canonical(3,s.cells,p.turns),
                            Arrays.copyOfRange(recorded,f*9,f*9+9)));
                }
            }
            boolean matches=false;
            for(byte[] candidate:FaceAlignment.find(3,recorded).legal)
                if(Arrays.equals(candidate,cube))matches=true;
            require(matches);
            byte[] saved=new byte[24];
            Arrays.fill(saved,(byte)-1);
            System.arraycopy(Puzzle.mixed(2,r),8,saved,8,4);
            s=new Scan(2);p=new ScanPose(2);
            for(int t=0;t<4;t++){
                image(s,saved,2,t);
                require(p.observed(s,saved,1)==2);
            }
        }
        System.out.println("PASS 200 unordered 3x3 scans, 4800 revisits, 800 rotated 2x2 duplicates");
    }
}
