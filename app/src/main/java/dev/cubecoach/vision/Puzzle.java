package dev.cubecoach.vision;
import java.util.Random;

final class Puzzle {
    static {System.loadLibrary("coach");}
    static native void turn(int n,byte[] facelets,int move);
    static native int check(int n,byte[] facelets);
    static native int[] solve(int n,byte[] facelets);
    static final String[] LABEL={"上","右","前","下","左","后"};
    static final String[] COLORS={"白","红","绿","黄","橙","蓝"};
    static final int[] INK={0xfff5f7ff,0xfffd4255,0xff19cf86,0xffffda34,0xffff882c,0xff3589ff};
    static final String LETTERS="URFDLB";
    static final int[][] AX={{0,1,0},{1,0,0},{0,0,1},{0,-1,0},{-1,0,0},{0,0,-1}};
    static final int[][] X={{1,0,0},{0,0,-1},{1,0,0},{1,0,0},{0,0,1},{-1,0,0}};
    static final int[][] Y={{0,0,1},{0,-1,0},{0,-1,0},{0,0,-1},{0,-1,0},{0,-1,0}};
    static String code(int m){return ""+LETTERS.charAt(m/3)+(m%3==1?"2":m%3==2?"′":"");}
    static String action(int m){return new String[]{"顺时针 90°","转动 180°","逆时针 90°"}[m%3];}
    static int inverse(int m){return m/3*3+2-m%3;}
    // Tangent motion d on a visible face with normal a maps to axis a x d.
    // Only an outer strip can turn. A middle-row swipe is left to orbit control.
    static int swipe(int n,int f,int col,int row,boolean horizontal,int sign){
        int[] a=AX[f],d=horizontal?X[f]:Y[f];
        int x=2*col-n+1,y=2*row-n+1;
        for(int j=0;j<3;j++){
            int k=(j+1)%3,l=(j+2)%3;
            int w=sign*(a[k]*d[l]-a[l]*d[k]);
            if(w==0)continue;
            int pos=(n-1)*a[j]+x*X[f][j]+y*Y[f][j];
            if(Math.abs(pos)!=n-1)return -1;
            for(int i=0;i<6;i++)if(AX[i][j]*pos>0)return i*3+(pos*w>0?2:0);
        }
        return -1;
    }
    static byte[] clean(int n){
        byte[] a=new byte[6*n*n];
        for(int i=0;i<a.length;i++)a[i]=(byte)(i/(n*n));
        return a;
    }
    static byte[] mixed(int n, Random rng){
        byte[] a=clean(n);
        int prev=-1;
        for(int i=0;i<(n==2?15:25);i++){
            int face;
            do{face=rng.nextInt(6);}while(face%3==prev);
            turn(n,a,face*3+rng.nextInt(3));
            prev=face%3;
        }
        return complete(n,a)?mixed(n,rng):a; // discard the generation sequence
    }
    static boolean complete(int n,byte[] a){
        if(a==null||a.length!=6*n*n)return false;
        for(int i=0;i<a.length;i++)if(a[i]!=a[i/(n*n)*n*n])return false;
        return check(n,a)==0;
    }
    static String error(int err){
        switch(err){
            case 1:return "还有未填写的色块。";
            case 2:return "请检查六种颜色的数量。";
            case 3:return "中心颜色与六面方向不一致。";
            case 4:return "角块颜色或排列有误，请核对朝向和三个相邻颜色。";
            case 5:return "有角块方向不合法，请检查角块朝向。";
            case 6:return "有重复或缺失的棱块，请核对相邻两面。";
            case 7:return "棱块的翻转方向不合法，请检查两侧颜色。";
            case 8:return "棱块和角块的排列不匹配，请检查六面方向。";
            default:return "未能验证解法，请重新检查输入。";
        }
    }
}
