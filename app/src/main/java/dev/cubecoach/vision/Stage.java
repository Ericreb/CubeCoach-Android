package dev.cubecoach.vision;
import android.content.Context;
import android.view.View;
import android.graphics.*;
import java.util.Arrays;

final class Stage extends View {
    static final int MINT=0xff67e5c2,INK=0xfff5f7fb,SOFT=0xffaabdd3,GOLD=0xffffc871;
    static final int[] COLOR={0xff35485f,0xfff4f6fb,0xffffd83e,0xffff485d,0xffff8a31,0xff1ed08e,0xff438aff};
    boolean guide=true;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Path outline=new Path();
    private final RectF rect=new RectF();
    private final int[] r=new int[35];
    private Bitmap image;
    private int n;
    private float unit;
    private String stats="";
    String error;
    private boolean demo;
    Stage(Context c){super(c);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);}
    boolean ready(){return r[31]!=0;}
    void clear(boolean demo,int n){
        this.demo=demo;this.n=n;error=null;image=null;
        Arrays.fill(r,0);r[30]=-2;stats="";invalidate();
    }
    void update(int[] pixels,int w,int h,int[] data,int fps){
        if(image==null || image.getWidth()!=w || image.getHeight()!=h)
            image=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        image.setPixels(pixels,0,w,0,0,w,h);
        System.arraycopy(data,0,r,0,r.length);
        stats=(fps==0?"—":Integer.toString(fps))+" FPS   /   分析 "+(data[34]/100)/10f+" ms";
        invalidate();
    }
    private void box(Canvas c,float x,float y,float w,float h,float radius,int color){
        p.setStyle(Paint.Style.FILL);p.setColor(color);rect.set(x,y,x+w,y+h);
        c.drawRoundRect(rect,radius,radius,p);
    }
    private void text(Canvas c,String s,float x,float baseline,float size,float max,int color,boolean heavy,boolean center){
        p.setTextAlign(center?Paint.Align.CENTER:Paint.Align.LEFT);
        p.setStyle(Paint.Style.FILL);p.setColor(color);p.setTypeface(heavy?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);
        p.setTextSize(size);float width=p.measureText(s);
        if(width>max)p.setTextSize(size*max/width);
        c.drawText(s,x,baseline,p);
    }
    private void frame(Canvas c,float w,float h){
        float u=Math.min(unit,Math.min(w/250,h/145));
        float round=u*19;
        box(c,0,0,w,h,round,0xff172537);
        c.save();outline.reset();outline.addRoundRect(0,0,w,h,round,round,Path.Direction.CW);c.clipPath(outline);
        if(image!=null && error==null){
            float s=Math.min(w/image.getWidth(),h/image.getHeight());
            float l=(w-s*image.getWidth())/2,t=(h-s*image.getHeight())/2;
            rect.set(l,t,w-l,h-t);c.drawBitmap(image,null,rect,p);
            if(r[2]>0){
                p.setStyle(Paint.Style.STROKE);p.setColor(r[0]==2?MINT:GOLD);p.setStrokeWidth(u*2);
                outline.reset();
                for(int i=0;i<4;i++) {
                    float x=l+s*r[4+2*i],y=t+s*r[5+2*i];
                    if(i==0)outline.moveTo(x,y);else outline.lineTo(x,y);
                }
                outline.close();c.drawPath(outline,p);p.setStyle(Paint.Style.FILL);
                for(int i=0;i<4;i++)c.drawCircle(l+s*r[4+i*2],t+s*r[5+i*2],u*3.4f,p);
            }else if(guide && !demo){
                float size=.55f*Math.min(w-2*l,h-2*t);
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2*u);p.setColor(0xaaffffff);
                for(int i=0;i<4;++i){
                    int dx=i%2==0?-1:1,dy=i<2?-1:1;
                    float x=w/2+dx*size/2,y=h/2+dy*size/2;
                    c.drawLine(x,y,x-dx*size*.18f,y,p);c.drawLine(x,y,x,y-dy*size*.18f,p);
                }
            }
        }else text(c,error==null?"正在准备画面…":error,w/2,h/2,15*u,w-16*u,INK,true,true);
        c.restore();
        String state=error!=null?"已暂停":r[0]==2?"已锁定":r[0]==1?"稳定中":r[0]==3?"暂时丢失":"寻找中";
        int indicator=r[0]==2?MINT:GOLD;
        box(c,10*u,10*u,83*u,26*u,13*u,0xe20b1625);
        p.setColor(indicator);c.drawCircle(23*u,23*u,3.3f*u,p);
        text(c,state,32*u,27*u,12*u,54*u,INK,true,false);
        String src=demo?"合成演示":r[3]!=0?"局部跟踪":"全画面搜索";
        box(c,w-96*u,10*u,86*u,26*u,13*u,0xe20b1625);
        text(c,src,w-53*u,27*u,11.5f*u,75*u,INK,false,true);
        if(!stats.isEmpty()){
            box(c,10*u,h-31*u,160*u,22*u,10*u,0xd0091320);
            text(c,stats,20*u,h-16*u,11*u,141*u,0xffe3ebf5,false,false);
        }
    }
    private void grid(Canvas c,float center,float y,float a,int start,boolean show){
        float d=a/n;
        for(int i=0;i<n*n;i++) {
            float l=center-a/2+(i%n)*d,t=y+(i/n)*d;
            box(c,l+1.2f*unit,t+1.2f*unit,d-2.4f*unit,d-2.4f*unit,d*.16f,COLOR[show?r[start+i]:0]);
        }
    }
    private void instruction(Canvas c,float w,float h){
        float u=Math.min(w/300f,Math.min(h/172f,unit*1.2f));
        box(c,0,0,w,h,19*unit,0xff172335);
        boolean won=r[32]!=0,ready=r[31]!=0,seen=r[0]==2;
        String head="先找一个彩色面",tip=demo?"演示会自动识别，不需要拍照":"展示打乱的一面，正对镜头稍停，无需对齐框线";
        int accent=INK;
        if(error!=null){head="相机未就绪";tip="可重试、切换镜头，或先使用演示";accent=GOLD;}
        else if(won){head="图案匹配，完成！";tip="单面匹配无法区分整颗旋转和单层转动";accent=MINT;}
        else if(r[30]==4){head="换一个不对称的面";tip="这个图案转动后可能一样，无法判断方向";accent=GOLD;}
        else if(ready && !seen){head="等画面稳定";tip="保留原目标，露出刚才那面并稍停一下";accent=GOLD;}
        else if(ready && r[30]<0){head="图案变了";tip="请展示原来的面，或点「重新识别」";accent=GOLD;}
        else if(ready) {
            boolean adjust=r[33]!=r[30];
            String action=r[30]==1?"顺时针转 90°":r[30]==3?"逆时针转 90°":"再转 180°";
            if(r[30]==2 && !adjust)action="转动 180°";
            head=(adjust && r[30]!=2?"还需":"")+action;
            if(adjust)accent=GOLD;
            tip=demo?"用下方按钮转动图案，让它和目标一致":"按画面方向转动朝向镜头的那一层，其他层不动";
        }
        text(c,head,w/2,29*u,19*u,w-22*u,accent,true,true);
        text(c,tip,w/2,51*u,12.5f*u,w-22*u,SOFT,false,true);
        float a=Math.min(h-90*u,Math.min(87*u,w*.29f)),y=(h-a-24*u+55*u)/2;
        float offset=Math.min(w*.235f,a*1.03f);
        grid(c,w/2-offset,y,a,12,seen);grid(c,w/2+offset,y,a,21,ready);
        float mid=y+a/2;
        p.setColor(won?MINT:SOFT);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2.4f*u);
        p.setStrokeCap(Paint.Cap.ROUND);
        if(!won){
            c.drawLine(w/2-13*u,mid,w/2+13*u,mid,p);
            c.drawLine(w/2+6*u,mid-7*u,w/2+13*u,mid,p);c.drawLine(w/2+6*u,mid+7*u,w/2+13*u,mid,p);
        }else{
            c.drawLine(w/2-10*u,mid,w/2-2*u,mid+7*u,p);c.drawLine(w/2-2*u,mid+7*u,w/2+12*u,mid-8*u,p);
        }
        text(c,"当前",w/2-offset,y+a+18*u,12*u,w/3,SOFT,false,true);
        text(c,"目标",w/2+offset,y+a+18*u,12*u,w/3,MINT,true,true);
        String label=head+"。"+tip;
        if(!label.contentEquals(getContentDescription()==null?"":getContentDescription()))setContentDescription(label);
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        float w=getWidth(),h=getHeight();if(w<1||h<1)return;
        boolean side=w>1.32f*h;
        unit=Math.min(getResources().getDisplayMetrics().density*1.45f,
                side?Math.min(w/600,h/190):Math.min(w/335,h/395));
        float gap=10*unit;
        float fw=side?(w-gap)*.50f:w,fh=side?h:(h-gap)*.555f;
        frame(c,fw,fh);
        c.save();c.translate(side?fw+gap:0,side?0:fh+gap);
        instruction(c,side?w-fw-gap:w,side?h:h-fh-gap);
        c.restore();
    }
}
