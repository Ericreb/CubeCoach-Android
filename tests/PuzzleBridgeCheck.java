package dev.cubecoach.vision;

import java.util.*;
public final class PuzzleBridgeCheck {
    static void check(boolean truth){if(!truth)throw new AssertionError();}
    static int dot(int i,int j,int k,int[] a){return i*a[0]+j*a[1]+k*a[2];}
    public static void main(String[] args){
        Random rng=new Random(20261227);
        for(int n:new int[]{2,3}){
            int z=n-1;
            // Check which layer moves and where its sticker travels. For a
            // quarter-turn the new normal must match the intended tangent.
            for(int f=0;f<6;f++)for(int col=0;col<n;col++)for(int row=0;row<n;row++){
                for(boolean horizontal:new boolean[]{false,true})for(int sign:new int[]{-1,1}){
                    int m=Puzzle.swipe(n,f,col,row,horizontal,sign);
                    if(n==3&&(horizontal?row:col)==1){check(m<0);continue;}
                    check(m>=0&&m<18&&m%3!=1);
                    check(Puzzle.inverse(m)==Puzzle.swipe(n,f,col,row,horizontal,-sign));
                    byte[] b=Puzzle.clean(n);
                    int idx=f*n*n+row*n+col;
                    b[idx]=99;
                    Puzzle.turn(n,b,m);
                    int end=0;while(end<b.length&&b[end]!=99)end++;
                    check(end<b.length);
                    int[] t=horizontal?Puzzle.X[f]:Puzzle.Y[f];
                    for(int k=0;k<3;k++)check(Puzzle.AX[end/(n*n)][k]==sign*t[k]);
                }
            }
            check(Puzzle.swipe(n,2,z,0,false,-1)==3);
            check(Puzzle.swipe(n,2,z,0,true,-1)==0);
            // Independently reconstruct a full frame of cubie stickers using
            // just the viewer's face axes. Compare a physical quarter-turn's
            // end geometry against the native facelet permutation.
            for(int face=0;face<6;face++){
                int[] axis=Puzzle.AX[face];
                byte[] actual=Puzzle.clean(n),expected=actual.clone();
                for(int i=0;i<expected.length;i++)actual[i]=(byte)i;
                for(int f=0;f<6;f++)for(int i=0;i<n*n;i++){
                    int[] p=new int[3],a=Puzzle.AX[f].clone();
                    for(int k=0;k<3;k++)p[k]=a[k]*z+Puzzle.X[f][k]*(2*(i%n)-z)+Puzzle.Y[f][k]*(2*(i/n)-z);
                    if(dot(p[0],p[1],p[2],axis)==z){
                        for(int[] v:new int[][]{p,a}){
                            int q=axis[0]!=0?0:axis[1]!=0?1:2;
                            int j=(q+1)%3,k=(q+2)%3,old=v[j];
                            v[j]=axis[q]*v[k];v[k]=-axis[q]*old;
                        }
                    }
                    int g=0;while(!Arrays.equals(Puzzle.AX[g],a))g++;
                    int col=(dot(p[0],p[1],p[2],Puzzle.X[g])+z)/2;
                    int row=(dot(p[0],p[1],p[2],Puzzle.Y[g])+z)/2;
                    expected[g*n*n+row*n+col]=(byte)(f*n*n+i);
                }
                Puzzle.turn(n,actual,face*3);
                check(Arrays.equals(actual,expected));
            }
            for(int i=0;i<40;i++){
                byte[] state=Puzzle.mixed(n,rng);
                check(!Puzzle.complete(n,state));
                byte[] snapshot=state.clone();
                int[] path=Puzzle.solve(n,state);
                check(Arrays.equals(state,snapshot)&&path.length>0);
                for(int m:path){check(m>=0&&m<18);Puzzle.turn(n,state,m);}
                check(Puzzle.complete(n,state));
                for(int j=path.length-1;j>=0;j--)Puzzle.turn(n,state,Puzzle.inverse(path[j]));
                check(Arrays.equals(state,snapshot));
            }
            byte[] blank=Puzzle.clean(n);blank[0]=-1;
            check(Puzzle.solve(n,blank)[0]<0);
        }
        System.out.println("PASS Java cubie geometry, 12 face axes, 312 swipe cases, 80 native solves and inverse playback");
    }
}
