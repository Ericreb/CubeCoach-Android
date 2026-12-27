package dev.cubecoach.vision;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;

/** Single screen-relative sweep for rotating the entire cube. The edge names
 * the side coming into view, so the current face travels the opposite way. */
final class PivotArrow {
    static final int SKY=0xff8fe3ff;
    static final String[] LABEL={"整颗向下翻","整颗向左转","整颗向上翻","整颗向右转"};
    private static final int NAVY=0xf508192d;
    private final Rect clip=new Rect();
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path ribbon=new Path();
    private final ArrowLight light;

    PivotArrow(){
        pen.setStrokeJoin(Paint.Join.ROUND);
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
        Path spine=new Path();
        spine.moveTo(-98,-11);
        spine.quadTo(-13,34,74,0);
        spine.lineTo(91,-7);
        light=new ArrowLight(spine,7.2f);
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
        // Keep the same clearance below the HUD. The instruction is already
        // in the bottom card, so no duplicate label over the camera feed.
        float space=2*Math.min(15*dp,Math.min(w*.12f,h*.15f))+7*dp;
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
        light.paint(canvas,ArrowLight.phase(now));
        canvas.restoreToCount(save);
    }
}
