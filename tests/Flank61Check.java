package dev.cubecoach.vision;

import static dev.cubecoach.vision.FlankCheck.*;
import java.util.Arrays;
import java.util.Random;

/** Large tilts at which either face may be the larger projection. */
public final class Flank61Check {
    private static void check(boolean ok,String label){
        if(!ok)throw new AssertionError(label);
    }
    private static int verifyGrid(byte[] got,byte[] expected){
        int seen=0;
        for(int i=0;i<9;i++)if(got[i]>=0){
            check(got[i]==expected[i],"misread cell "+i);
            seen++;
        }
        check(got[4]>=0,"missing center");
        return seen;
    }
    private static void verifyQuad(float[] q){
        for(int i=0;i<8;i+=2){
            int j=(i+2)%8,k=(i+4)%8;
            float ux=q[j]-q[i],uy=q[j+1]-q[i+1],vx=q[k]-q[i],vy=q[k+1]-q[i+1];
            check(ux*vy-uy*vx>100,"mirrored or degenerate quad");
        }
    }
    private static boolean verify(Flank f,byte[] cube,int grip,int edge,int tilt,int roll){
        if(f==null)return false;
        boolean flip=f.edge==(edge^2);
        check(f.edge==edge||flip,"wrong fold axis");
        int adj=neighbor(grip,edge);
        check(verifyGrid(f.front,grid(cube,flip?adj:grip))>=8,"sparse front");
        check(verifyGrid(f.cells,grid(cube,flip?grip:adj))==f.count&&f.count>=7,"sparse side");
        check(Math.abs(Math.toDegrees(f.tilt)-(flip?90-tilt:tilt))<8,"tilt");
        check(Math.abs(Math.toDegrees(f.roll)-roll)<6,"roll");
        check(f.cx>0&&f.cx<240&&f.cy>0&&f.cy<320&&f.span>50,"main pose");
        verifyQuad(f.quad); verifyQuad(f.sideQuad);
        for(int k=0;k<2;k++){
            int a=((f.edge+k)&3)*2,b=((f.edge+3-k)&3)*2;
            check(Math.abs(f.quad[a]-f.sideQuad[b])<.01f&&
                    Math.abs(f.quad[a+1]-f.sideQuad[b+1])<.01f,"open fold");
        }
        return true;
    }
    public static void main(String[] args){
        Random rng=new Random(6145);
        int equal=0,varied=0;
        Scan lost=new Scan(3);lost.w=240;lost.h=320;
        for(int grip=0;grip<24;grip++)for(int edge=0;edge<4;edge++){
            // One or two colors per face, including the last move of a solve.
            byte[] cube=Puzzle.clean(3);
            if(grip%3!=0)Puzzle.turn(3,cube,3*((grip+edge)%6));
            int[] pixels=frame(cube,grip,edge,45,3);
            if(verify(Flank.readWide(scan(pixels),pixels),cube,grip,edge,45,3))equal++;
        }
        check(equal>=90,"45-degree reads "+equal);

        // Vary both sides of the crossover without a square finder prior.
        for(int i=0;i<144;i++){
            byte[] cube=i%5==0?RedCaseCheck.initial():Puzzle.mixed(3,rng);
            int grip=rng.nextInt(24),edge=i%4,roll=rng.nextInt(21)-10;
            int tilt=i<48?43+rng.nextInt(5):25+rng.nextInt(38);
            int[] pixels=render(cube,grip,edge,tilt,roll,
                    2.5+rng.nextDouble(),313,rng.nextInt(31)-15,rng.nextInt(31)-15,0);
            if(verify(Flank.readWide(lost,pixels),cube,grip,edge,tilt,roll))varied++;
        }
        check(varied>=125,"mixed reads "+varied);
        for(int mode=1;mode<=8;mode++)for(int edge=0;edge<4;edge++){
            for(int tilt:new int[]{0,25,45}){
                int[] p=render(RedCaseCheck.initial(),20,edge,tilt,0,2.85,313,0,0,mode);
                check(Flank.readWide(lost,p)==null,"background "+mode+" tilted "+tilt);
            }
        }
        int[] p=new int[240*320];
        Arrays.fill(p,0xffe31b1b);
        check(Flank.readWide(lost,p)==null,"uniform image");
        for(int i=0;i<p.length;i++)p[i]=rng.nextInt();
        check(Flank.readWide(lost,p)==null,"noise");
        System.out.println("Flank wide 45 deg "+equal+"/96, varied "+varied+"/144, 98 negatives");
    }
}
