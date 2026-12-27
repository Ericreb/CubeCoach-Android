package dev.cubecoach.vision;

import java.util.*;

/** Compare the pruned search with an independent enumeration of 4^6 rotations. */
public final class AlignmentCheck {
    private static final Random random=new Random(12719);
    private static void expect(boolean ok) { if (!ok) throw new AssertionError(); }

    // Direct source coordinates for each destination. Two bits per face, URFDLB.
    private static byte[] rotate(int n,byte[] src,int code) {
        byte[] dst=new byte[src.length];
        for (int f=0;f<6;f++,code>>=2) {
            int off=f*n*n;
            for (int i=0;i<n;i++) for (int j=0;j<n;j++) {
                int at;
                switch(code&3) {
                    case 1: at=(n-1-j)*n+i;break;
                    case 2: at=(n-1-i)*n+n-1-j;break;
                    case 3: at=j*n+n-1-i;break;
                    default: at=i*n+j;
                }
                dst[off+i*n+j]=src[off+at];
            }
        }
        return dst;
    }
    private static byte[] twist(int n,byte[] state,int direction) {
        int x=n*n-1,y=n*n,z=2*n*n+n-1;
        byte[] t=state.clone();
        t[x]=state[direction==1?z:y];
        t[y]=state[direction==1?x:z];
        t[z]=state[direction==1?y:x];
        return t;
    }
    private static boolean contains(List<byte[]> states,byte[] wanted) {
        for (byte[] state:states) if (Arrays.equals(state,wanted)) return true;
        return false;
    }
    private static void validate(int n,byte[] scan,List<byte[]> list,boolean twisted) {
        int last=-1;
        Set<String> seen=new HashSet<>();
        for (byte[] candidate:list) {
            expect(seen.add(Arrays.toString(candidate)));
            expect(Puzzle.check(n,candidate)==(twisted?5:0));
            if (twisted) expect(Puzzle.check(n,twist(n,candidate,1))==0 ||
                                 Puzzle.check(n,twist(n,candidate,2))==0);
            int score=0,code=0;
            for (int f=0;f<6;f++) {
                int t=FaceAlignment.turns(n,scan,candidate,f);
                expect(t>=0 && t<=3);
                code|=t<<(f*2);
                if (t!=0) score+=10+(t==2?2:1);
            }
            expect(Arrays.equals(rotate(n,scan,code),candidate));
            expect(score>=last);
            last=score;
        }
    }
    private static void exhaustive(int n,byte[] scan,FaceAlignment result) {
        Set<String> legal=new HashSet<>(),twisted=new HashSet<>();
        for (int r=0;r<4096;r++) {
            byte[] a=rotate(n,scan,r);
            int code=Puzzle.check(n,a);
            if (code==0) legal.add(Arrays.toString(a));
            if (code==5 && (Puzzle.check(n,twist(n,a,1))==0 ||
                            Puzzle.check(n,twist(n,a,2))==0)) twisted.add(Arrays.toString(a));
        }
        for (byte[] a:result.legal) expect(legal.remove(Arrays.toString(a)));
        for (byte[] a:result.twisted) expect(twisted.remove(Arrays.toString(a)));
        expect(legal.isEmpty()&&twisted.isEmpty());
    }
    private static void basic(int n) {
        byte[] clean=Puzzle.clean(n);
        FaceAlignment solved=FaceAlignment.find(n,clean);
        expect(solved.legal.size()==1 && solved.twisted.isEmpty());
        exhaustive(n,clean,solved);
        for(int f=0;f<6;f++)expect(FaceAlignment.turns(n,clean,clean,f)==0);
        // A right half turn and a left half turn produce the same six
        // photos after reorienting the four striped sides by 180 degrees.
        // The valid as-scanned state must not hide a second valid state.
        byte[] left=clean.clone(),right=clean.clone();
        Puzzle.turn(n,left,13); Puzzle.turn(n,right,4);
        FaceAlignment bothSides=FaceAlignment.find(n,right);
        expect(contains(bothSides.legal,left) && Arrays.equals(bothSides.legal.get(0),right));
        validate(n,right,bothSides.legal,false);
        exhaustive(n,right,bothSides);
        byte[] wrong=clean.clone();wrong[0]=-1;
        none(n,wrong);wrong[0]=1;none(n,wrong);
        wrong=clean.clone();
        for (int k=0;k<wrong.length;k++) {
            if (wrong[k]==1) wrong[k]=4;
            else if (wrong[k]==4) wrong[k]=1;
        }
        none(n,wrong);
        if (n==3) {
            wrong=clean.clone();wrong[5]=1;wrong[10]=0;
            byte[] both=twist(3,wrong,1);
            FaceAlignment r=FaceAlignment.find(n,both);
            expect(!contains(r.twisted,both));
            exhaustive(n,both,r);
            wrong=clean.clone();wrong[10]=2;wrong[19]=1;
            both=twist(3,wrong,2);r=FaceAlignment.find(n,both);
            expect(!contains(r.twisted,both));
            exhaustive(n,both,r);
        }
    }
    private static void none(int n,byte[] state) {
        FaceAlignment r=FaceAlignment.find(n,state);
        expect(r.legal.isEmpty()&&r.twisted.isEmpty());
    }
    // Regression for wrongly oriented top and bottom photos plus a twist.
    // Use synthetic edges. Neither a screenshot nor the user's edge state
    // is required to test the correction.
    private static void oppositePhotoRotations() {
        byte[] input=Puzzle.clean(3);
        String[] ids={"RDUD","LRUF","DFRL","ULBB","BFUR","BLDF"};
        int[] corners={0,2,8,6};
        for(int f=0;f<6;f++)for(int j=0;j<4;j++)
            input[9*f+corners[j]]=(byte)Puzzle.LETTERS.indexOf(ids[f].charAt(j));
        requirePhotoFix(input);
    }
    private static void requirePhotoFix(byte[] input) {
        expect(Puzzle.check(3,input)==4);
        FaceAlignment result=FaceAlignment.find(3,input);
        expect(result.legal.isEmpty()&&result.twisted.size()==1);
        byte[] corrected=result.twisted.get(0);
        for(int f=0;f<6;f++){
            int expected=f==0?3:f==3?1:0;
            expect(FaceAlignment.turns(3,input,corrected,f)==expected);
        }
        expect(new CornerMath(3,corrected).options.size()==8);
        input[5]=1;input[10]=0; // flip one edge as well
        none(3,input);
    }
    public static void main(String[] args) {
        oppositePhotoRotations();
        int total=0,ambiguous=0,overlap=0;
        for (int n:new int[]{2,3}) {
            basic(n);
            long[] times=new long[240];
            int index=0;
            for (int trial=0;trial<120;trial++) {
                byte[] base=Puzzle.mixed(n,random);
                for (int k=0;k<2;k++) {
                    byte[] target=k==0?base:twist(n,base,trial%2+1);
                    int rotation=random.nextInt(4096);
                    byte[] input=rotate(n,target,rotation),snapshot=input.clone();
                    long start=System.nanoTime();
                    FaceAlignment result=FaceAlignment.find(n,input);
                    times[index++]=System.nanoTime()-start;
                    expect(Arrays.equals(input,snapshot));
                    expect(contains(k==0?result.legal:result.twisted,target));
                    validate(n,input,result.legal,false);
                    validate(n,input,result.twisted,true);
                    if (trial<6) exhaustive(n,input,result);
                    if (result.legal.size()>1||result.twisted.size()>1) ambiguous++;
                    if (!result.legal.isEmpty()&&!result.twisted.isEmpty()) overlap++;
                    total++;
                }
            }
            Arrays.sort(times);
            System.out.printf(Locale.ROOT,"%dx%d %d cases, p50 %.3f ms, p95 %.3f ms%n",
                n,n,index,times[index/2]/1e6,times[index*95/100]/1e6);
        }
        System.out.println("PASS "+total+" photo orientations including 240 twists, "+ambiguous+
                           " ambiguous, "+overlap+" offering both legal and twisted states");
    }
}
