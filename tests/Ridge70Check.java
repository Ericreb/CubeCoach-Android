package dev.cubecoach.vision;

import java.util.Random;
import java.util.Arrays;
import static dev.cubecoach.vision.FlankCheck.*;

/** Display-only oblique geometry with the strict color finder disabled. */
public final class Ridge70Check {
    public static void main(String[] args){
        Scan s=new Scan(3);s.w=240;s.h=320;
        byte[] cube=RedCaseCheck.initial();
        Random rng=new Random(704);
        int found=0,wrong=0,bad=0,negative=0;
        for(int k=0;k<192;k++){
            int grip=k%24,edge=k/24%4;
            int roll=rng.nextInt(39)-19;
            int tilt=23+rng.nextInt(44);
            int[] p=render(k%3==0?Puzzle.clean(3):cube,grip,edge,tilt,roll,
                    2.5+rng.nextDouble(),313,rng.nextInt(35)-17,rng.nextInt(35)-17,0);
            Ridge r=Ridge.read(s,p,k);
            if(r==null)continue;
            found++;
            int g=neighbor(grip,edge);
            boolean flip=r.edge==(edge^2);
            if(r.time!=k||r.edge!=edge&&!flip||r.front!=(flip?g:grip)/4||r.side!=(flip?grip:g)/4){
                System.out.println("bad center pair "+k+" "+tilt+" "+roll+" -> "+r.front+","+r.edge+","+r.side);wrong++;
            }
            if(Math.abs(Math.toDegrees(r.tilt)-(flip?90-tilt:tilt))>12||Math.abs(Math.toDegrees(r.roll)-roll)>8){
                System.out.println("bad pose "+k+" "+tilt+" "+roll+" -> "+Math.round(Math.toDegrees(r.tilt))+" "+Math.round(Math.toDegrees(r.roll)));bad++;
            }
        }
        for(int mode=0;mode<=8;mode++)for(int edge=0;edge<4;edge++){
            for(int tilt:new int[]{0,25,45}){
                if(mode==0&&tilt>0)continue;
                int[] p=render(cube,20,edge,tilt,0,2.85,313,0,0,mode);
                if(Ridge.read(s,p,700)!=null){System.out.println("false hit "+mode+" "+edge+" "+tilt);negative++;}
            }
        }
        int[] p=new int[s.w*s.h];
        Arrays.fill(p,0xffe31b1b);
        if(Ridge.read(s,p,701)!=null)negative++;
        for(int i=0;i<p.length;i++)p[i]=rng.nextInt();
        if(Ridge.read(s,p,702)!=null)negative++;
        System.out.println("Ridge found "+found+"/192, incorrect center pairs "+wrong+", bad pose "+bad+", negative hits "+negative);
        if(found<165||wrong>0||bad>0||negative>0)throw new AssertionError("ridge check");
    }
}
