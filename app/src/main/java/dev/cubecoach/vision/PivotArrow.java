package dev.cubecoach.vision;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.Typeface;

/** Single screen-relative sweep for rotating the entire cube. The edge names
 * the side coming into view, so the current face travels the opposite way. */
final class PivotArrow {
    static final int SKY=0xff8fe3ff;
    static final String[] LABEL={"整颗向下翻","整颗向左转","整颗向上翻","整颗向右转"};
    private static final int NAVY=0xf508192d;
    private final Rect clip=new Rect();
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path ribbon=new Path();

    PivotArrow(){
        pen.setStrokeJoin(Paint.Join.ROUND);
        pen.setTypeface(Typeface.DEFAULT_BOLD);
        pen.setTextAlign(Paint.Align.CENTER);
        // A tapered band spans the whole cube, with no row outline or grid.
        // The head follows the tangent of the sweep near the far silhouette.
        ribbon.moveTo(-100,-14.5f);
        ribbon.quadTo(-13,30,72,-5);
        ribbon.lineTo(68,-14);
        ribbon.lineTo(100,-10);
        ribbon.lineTo(80,14);
        ribbon.lineTo(76,5);
        ribbon.quadTo(-13,38,-100,-9.5f);
        ribbon.close();
    }

    private static float clamp(float x,float lo,float hi){
        return Math.max(lo,Math.min(hi,x));
    }

    /** Draw in preview pixels. The caller clips to the area between HUDs. */
    void draw(Canvas canvas,float density,float cx,float cy,float side,int edge,long now){
        if(edge<0||edge>3||!canvas.getClipBounds(clip))return;
        float dp=Float.isFinite(density)&&density>0?density:1;
        float pad=5*dp,w=clip.width()-2*pad,h=clip.height()-2*pad;
        if(w<60*dp||h<60*dp)return;
        if(!Float.isFinite(cx)||!Float.isFinite(cy)||!Float.isFinite(side)||side<=0||
                cx<clip.left||cx>clip.right||cy<clip.top||cy>clip.bottom){
            cx=clip.exactCenterX();cy=clip.exactCenterY();
            side=Math.min(w,h)*.68f;
        }
        boolean vertical=(edge&1)==0;
        String text=LABEL[edge];
        float font=Math.min(15*dp,Math.min(w*.12f,h*.15f));
        pen.setTextSize(font);
        float badgeW=Math.min(w/2,pen.measureText(text)/2+font*.9f);
        float badgeH=font,space=2*badgeH+7*dp;
        // Reserve the label before sizing and clamping the sweep. This also
        // keeps the point in view when the detected face extends offscreen.
        float fit=vertical?Math.min((h-space)/2,2*w):Math.min(w/2,2*(h-space));
        float half=Math.min(fit,Math.max(62*dp,side*.605f));
        float rx=vertical?half*.25f:half,ry=vertical?half:half*.25f;
        float x=clamp(cx,clip.left+pad+rx,clip.right-pad-rx);
        float y=clamp(cy,clip.top+pad+space+ry,clip.bottom-pad-ry);
        int save=canvas.save();
        canvas.translate(x,y);
        if(vertical)canvas.rotate(90);
        float scale=half/100;
        canvas.scale(edge==1||edge==2?-scale:scale,scale);
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeWidth(2*clamp(half*.017f,1.6f*dp,3*dp)/scale);
        pen.setColor(NAVY);canvas.drawPath(ribbon,pen);
        pen.setStyle(Paint.Style.FILL);pen.setColor(SKY);
        canvas.drawPath(ribbon,pen);
        // This glint moves only in the requested direction. It is not a meter.
        float t=(now%1200)/1200f;
        float alpha=Math.min(1,Math.min(t,1-t)*7);
        pen.setColor(0x00ffffff|((int)(255*alpha)<<24));
        canvas.drawCircle(-100+174*t,-12+t*(92-80*t),2.4f,pen);
        canvas.restoreToCount(save);

        float bx=clamp(cx,clip.left+pad+badgeW,clip.right-pad-badgeW);
        float by=Math.max(clip.top+pad+badgeH,y-Math.max(ry,side*.5f)-badgeH-7*dp);
        pen.setColor(NAVY);
        canvas.drawRoundRect(bx-badgeW,by-badgeH,bx+badgeW,by+badgeH,badgeH,badgeH,pen);
        pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(dp);pen.setColor(SKY);
        canvas.drawRoundRect(bx-badgeW,by-badgeH,bx+badgeW,by+badgeH,badgeH,badgeH,pen);
        pen.setStyle(Paint.Style.FILL);
        canvas.drawText(text,bx,by-(pen.ascent()+pen.descent())*.5f,pen);
    }
}
