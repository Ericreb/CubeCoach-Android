package dev.cubecoach.vision;

import java.util.Arrays;

/** Camera-to-solver regressions for ordinary states containing uniform faces. */
public final class SolidFlowCheck {
    private static final int W=240,H=320;
    private static final int[] COLORS={0xeaeef1,0xdc142f,0x18ba69,0xffdc12,0xf56619,0x1a55df};
    private final int n,area;
    private final Scan scan;
    private final ScanPose pose;
    private final byte[] stored;
    private byte[] last;
    private int requested=Scan.ORDER[0],automatic,confirmed,solids;
    private long now=2500,savedAt;

    private SolidFlowCheck(int size){
        n=size;area=n*n;
        scan=new Scan(n);scan.follow=true;
        pose=new ScanPose(n);
        stored=new byte[area*6];Arrays.fill(stored,(byte)-1);
        if(n==3)for(int i=0;i<6;i++)stored[i*area+4]=(byte)i;
    }
    private static void check(boolean ok,String msg){
        if(!ok)throw new AssertionError(msg);
    }

    // With gaps disabled all stickers merge into one colored square of paper.
    private int[] frame(byte[] cube,int f,int shift,boolean gaps){
        int[] pix=new int[W*H];
        int side=156,cx=126+shift,cy=154-shift;
        double angle=Math.toRadians((f%3-1)*6);
        double c=Math.cos(angle),s=Math.sin(angle);
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            double u=((x-cx)*c+(y-cy)*s)*n/side+n*.5;
            double v=((y-cy)*c-(x-cx)*s)*n/side+n*.5;
            int rgb=0x342b25;
            if(u>=0&&v>=0&&u<n&&v<n){
                int col=(int)u,row=(int)v;
                double dx=Math.max(0,Math.abs(u-col-.5)-.35);
                double dy=Math.max(0,Math.abs(v-row-.5)-.35);
                rgb=gaps&&dx*dx+dy*dy>.0144?0x111318:COLORS[cube[f*area+row*n+col]];
            }
            pix[y*W+x]=0xff000000|rgb;
        }
        return pix;
    }
    private void save(int f,boolean byHand){
        check(!scan.filled(stored,f)&&scan.fits(stored,f),"Overwrite or count violation");
        byte[] raw=ScanPose.canonical(n,scan.cells,n==3?pose.turns:0);
        System.arraycopy(raw,0,stored,f*area,area);
        if(byHand)confirmed++;else automatic++;
        last=raw;savedAt=now;
        requested=scan.next(stored,f);
        scan.reset();
    }
    private void show(byte[] cube,int f,String label){
        boolean solid=true;
        for(int j=1;j<area;j++)if(cube[f*area+j]!=cube[f*area])solid=false;
        if(solid)solids++;
        int[] a=frame(cube,f,0,true),b=frame(cube,f,1,true);
        int start=automatic;
        for(int tick=0;tick<12;tick++){
            now+=110;
            scan.push(tick%2==0?a:b,W,H,.5f,.5f,.68f,now);
            int seen=pose.observed(scan,stored,requested);
            boolean duplicate=n==2&&seen!=requested;
            boolean found=pose.update(scan,stored,seen);
            if(!found||duplicate||!scan.stable||!scan.mayAutoSave(stored,seen,last)||now-savedAt<=700)continue;
            check(seen==f&&automatic==start,"Unexpected capture "+label);
            check(!solid||scan.solid&&scan.located,"Solid detection lost "+label);
            save(seen,false);
        }
        // Opposing striped faces of a 2x2 half-turn can look identical when
        // rotated. The ordered scan then needs an explicit confirmation.
        if(automatic==start&&n==2&&!solid&&pose.observed(scan,stored,requested)!=requested){
            check(f==requested&&scan.ready&&scan.quality==area,"Invalid duplicate "+label);
            save(f,true);
        }
        check(scan.filled(stored,f),label+" missing "+Puzzle.LABEL[f]+", solid="+solid+
                " located="+scan.located+" quality="+scan.quality+" evidence="+scan.evidence+
                " seams="+scan.measurements[28]+"/"+scan.measurements[29]);
    }
    private void rejectPaper(){
        byte[] clean=Puzzle.clean(n);
        for(int f=0;f<6;f++){
            int[] flat=frame(clean,f,0,false);
            for(int t=0;t<15;t++){
                scan.push(flat,W,H,.5f,.5f,.68f,now+=110);
                check(!scan.ready,n+"x"+n+" accepted a plain colored square "+f);
            }
            scan.reset();
        }
    }
    private void checkTransition(){
        int[] bg=new int[W*H];
        Arrays.fill(bg,0xff000000|COLORS[1]);
        int[] face=frame(Puzzle.clean(n),1,0,true);
        int[] moved=frame(Puzzle.clean(n),1,23,true);
        for(int t=0;t<15;t++){
            scan.push(bg,W,H,.5f,.5f,.68f,now+=110);
            check(!scan.ready,"Flat field accepted");
        }
        // A background of the same color must not shorten the dwell time.
        // Even if the color readings do not change, the grid must stay put.
        for(int[] view:new int[][]{face,moved,face}){
            for(int t=0;t<6;t++){
                scan.push(view,W,H,.5f,.5f,.68f,now+=110);
                check(scan.solid&&scan.located&&!scan.ready,"Unstable grid accepted or lost");
            }
        }
        for(int t=0;t<6;t++)scan.push(face,W,H,.5f,.5f,.68f,now+=110);
        check(scan.ready,"Settled solid face missed");
    }
    private int exercise(int[] moves,int expectedSolid,String label){
        byte[] goal=Puzzle.clean(n);
        for(int m:moves)Puzzle.turn(n,goal,m);
        for(int f:Scan.ORDER)show(goal,f,label);
        check(solids==expectedSolid&&automatic+confirmed==6,label+" incorrect face count");
        FaceAlignment matches=FaceAlignment.find(n,stored);
        byte[] actual=null;
        for(byte[] option:matches.legal)if(Arrays.equals(goal,option))actual=option.clone();
        check(actual!=null,label+" failed to retain actual state");
        int[] steps=Puzzle.solve(n,actual);
        if(moves.length<=1)check(steps.length==moves.length,label+" unnecessary turns");
        for(int m:steps){
            check(m>=0&&m<18,label+" invalid move "+m);
            Puzzle.turn(n,actual,m);
        }
        // A solved 2x2 may be a whole-cube rotation of the reference.
        check(Puzzle.complete(n,actual),label+" failed replay");
        return matches.legal.size();
    }
    public static void main(String[] args){
        for(int n:new int[]{2,3}){
            new SolidFlowCheck(n).rejectPaper();
            new SolidFlowCheck(n).checkTransition();
            int automatic=0,confirmed=0,solids=0,ambiguous=0;
            for(int t=-1;t<24;t++){
                String label=n+"x"+n+" case "+t;
                SolidFlowCheck test=new SolidFlowCheck(n);
                int options;
                if(t<0)options=test.exercise(new int[0],6,label);
                else if(t<18)options=test.exercise(new int[]{t},2,label);
                else {
                    // A Sune around each axis leaves exactly its opposite face solid.
                    int u=3*(t-18),r=3*((t-18+1)%6);
                    options=test.exercise(new int[]{r,u,r+2,u,r,u+1,r+2},1,label);
                }
                automatic+=test.automatic;confirmed+=test.confirmed;solids+=test.solids;
                if(options>1)ambiguous++;
            }
            check(solids==48&&confirmed==(n==2?12:0),"Unexpected number of confirmations");
            System.out.println("PASS "+n+"x"+n+" solved, 18 one-turn, 6 single-solid states; "+
                    solids+" solid faces recorded automatically, "+automatic+" automatic total, "+
                    confirmed+" matching stripes confirmed, "+ambiguous+" ambiguous, 6 colored cards rejected");
        }
    }
}
