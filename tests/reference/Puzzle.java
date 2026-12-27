package dev.cubecoach.vision;
import java.util.Random;

final class Puzzle {
    // JVM-only test copy. No solver or native detector.
    private static int dot(int[] a,int[] b){
        return a[0]*b[0]+a[1]*b[1]+a[2]*b[2];
    }
    private static int[] rotate(int[] v,int[] axis){
        int[] out=new int[3];
        int d=dot(v,axis);
        for(int k=0;k<3;k++){
            int i=(k+1)%3,j=(k+2)%3;
            out[k]=d*axis[k]+v[i]*axis[j]-v[j]*axis[i];
        }
        return out;
    }
    private static int[][] permutations(int n){
        int count=6*n*n, m=n-1;
        int[][] map=new int[18][count];
        for(int f=0;f<6;f++)for(int i=0;i<count;i++){
            int face=i/(n*n), x=2*(i%n)-m,y=2*(i/n%n)-m;
            int[] side=AX[face],pos=new int[3],axis=AX[f];
            for(int d=0;d<3;d++) pos[d]=m*side[d]+x*X[face][d]+y*Y[face][d];
            for(int k=0;k<3;k++){
                if(dot(pos,axis)==m){pos=rotate(pos,axis);side=rotate(side,axis);}
                int h=0;while(dot(AX[h],side)!=1)h++;
                map[3*f+k][i]=h*n*n+(dot(pos,Y[h])+m)/2*n+(dot(pos,X[h])+m)/2;
            }
        }
        return map;
    }
    private static final class Tables {
        static final int[][] small=permutations(2),large=permutations(3);
    }
    static void turn(int n,byte[] facelets,int move){
        if(move<0||move>=18||(n!=2&&n!=3)||facelets.length!=6*n*n)return;
        int[] p=(n==2?Tables.small:Tables.large)[move];
        byte[] prev=facelets.clone();
        for(int i=0;i<p.length;i++)facelets[p[i]]=prev[i];
    }
    private static final int[][] corners = {{0,1,2},{0,2,4},{0,4,5},{0,5,1},{3,2,1},{3,4,2},{3,5,4},{3,1,5}};
    private static final int[][] edges = {{0,1},{0,2},{0,4},{0,5},{3,1},{3,2},{3,4},{3,5},{2,1},{2,4},{5,4},{5,1}};
    private static int index(int n,int f,int[] pos){
        return n*n*f+((dot(pos,Y[f])+n-1)/2)*n+(dot(pos,X[f])+n-1)/2;
    }
    private static int[] colorsAt(int n,byte[] s,int[] faces){
        int[] pos=new int[3],labels=new int[faces.length];
        for(int face:faces)for(int j=0;j<3;j++)pos[j]+=AX[face][j]*(n-1);
        for(int j=0;j<faces.length;j++)labels[j]=s[index(n,faces[j],pos)];
        return labels;
    }
    static int check(int n,byte[] s){
        if((n!=2&&n!=3)||s==null||s.length!=n*n*6)return 1;
        int[] freq=new int[6];
        for(byte i:s){if(i<0||i>5)return 1;freq[i]++;}
        for(int i:freq)if(i!=n*n)return 2;
        if(n==3){
            for(int i=0;i<6;i++)if(s[9*i+4]!=i)return 3;
        }else{
            int[] colors=colorsAt(n,s,corners[6]),map=new int[6];
            if(dot(AX[colors[0]],AX[colors[1]])!=0||dot(rotate(AX[colors[0]],AX[colors[1]]),AX[colors[2]])!=-1)return 4;
            for(int k=0;k<3;k++){
                map[colors[k]]=corners[6][k];
                map[(colors[k]+3)%6]=(corners[6][k]+3)%6;
            }
            s=s.clone();for(int i=0;i<s.length;i++)s[i]=(byte)map[s[i]];
        }
        int parity=0;
        for(int[][] table:new int[][][]{corners,edges}){
            int count=table[0].length,bits=0,rotation=0;
            for(int[] faces:table){
                int[] colors=colorsAt(n,s,faces);
                int id=-1;
                for(int j=0;j<table.length;j++)for(int k=0;k<count;k++){
                    int t=0;
                    while(t<count&&colors[(k+t)%count]==table[j][t])t++;
                    if(t==count){id=j;rotation+=k;}
                }
                if(id<0||(bits&(1<<id))!=0)return count==3?4:6;
                parity^=Integer.bitCount(bits>>(id+1))&1;
                bits|=1<<id;
            }
            if(rotation%count!=0)return count==3?5:7;
            if(n==2)return 0;
        }
        return parity!=0?8:0;
    }
    static int[] solve(int n,byte[] facelets){throw new UnsupportedOperationException("No JVM solver");}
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
