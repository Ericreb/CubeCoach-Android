package dev.cubecoach.vision;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;

/** An unfolding side panel and miniature whole-cube gesture. No turn arrows.
 * An edge in detector coordinates is top, right, bottom or left, clockwise. */
final class TiltOverlay {
    static final int SKY=0xff8fe3ff;
    private static final int NAVY=0xf00a1c30;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path face=new Path(),grid=new Path();
    private final float dp;
    TiltOverlay(float density){
        dp=density;
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setTypeface(Typeface.DEFAULT_BOLD);
    }
    private void ink(int color,float w){
        p.setColor(color);
        p.setStyle(w>0?Paint.Style.STROKE:Paint.Style.FILL);
        if(w>0)p.setStrokeWidth(w);
    }
    // The near edge of the suggested side is at y=0. Its receding far
    // edge is shorter. Unlike the camera overlay this is never a detection.
    private void pane(Canvas c,float a,float b,float depth,int color,boolean small){
        face.rewind();face.moveTo(-a,0);face.lineTo(a,0);
        face.lineTo(b,-depth);face.lineTo(-b,-depth);face.close();
        ink(small?0xff4cadd1:0x6931afed,0);c.drawPath(face,p);
        grid.rewind();
        for(int j=1;j<3;j++){
            float k=j/3f,half=a+(b-a)*k,t=2*k-1;
            grid.moveTo(-half,-k*depth);grid.lineTo(half,-k*depth);
            grid.moveTo(t*a,0);grid.lineTo(t*b,-depth);
        }
        ink(0xbd031425,small?dp:dp*3.6f);c.drawPath(face,p);
        ink(SKY,small?.85f*dp:dp*2);c.drawPath(face,p);
        ink(small?NAVY:0xc78fe3ff,small?.75f*dp:dp*1.15f);c.drawPath(grid,p);
        float r=small?2.9f*dp:Math.min(dp*11,Math.max(dp*6,depth*.17f));
        ink(NAVY,0);c.drawCircle(0,-depth*.5f,r+dp*(small?.8f:2.8f),p);
        ink(color,0);c.drawCircle(0,-depth*.5f,r,p);
        if(!small){ink(0xfff0fcff,dp*1.4f);c.drawCircle(0,-depth*.5f,r+.6f*dp,p);}
    }
    // The icon keeps the far edge of the front in view while the adjacent
    // plane opens. Both surfaces tilt together; the rows never slide.
    private void icon(Canvas c,float x,float y,int edge,float progress,int color){
        int save=c.save();c.translate(x,y);c.rotate(90*edge);
        float half=dp*13,depth=dp*(4+10*progress);
        float span=dp*(25-5*progress);
        c.translate(0,(depth-span)*.5f);
        ink(0xffe0f3fa,0);c.drawRoundRect(-half,0,half,span,dp*2,dp*2,p);
        ink(NAVY,dp);
        for(int i=1;i<3;i++){
            float col=half*(2*i/3f-1),row=i*span/3;
            c.drawLine(col,0,col,span,p);c.drawLine(-half,row,half,row,p);
        }
        pane(c,half,half-depth*.25f,depth,color,true);
        c.restoreToCount(save);
    }
    private static float clamp(float x,float lo,float hi){return Math.max(lo,Math.min(hi,x));}
    void draw(Canvas c,Guidance hint,boolean located,float cx,float cy,float span,float roll,
              float left,float right,float top,float bottom,long now){
        if(hint.phase!=Guidance.TILT||hint.edge<0||bottom-top<dp*48||right-left<dp*115)return;
        float cycle=Math.max(0,now-hint.since)%1550/1550f;
        float t=Math.min(1,cycle/.58f);
        float k=t*t*(3-2*t);
        int tint=hint.center>=0?Puzzle.INK[hint.center]:SKY;
        int save=c.save();
        c.clipRect(left,top,right,bottom);
        if(located&&span>dp*62){
            int m=c.save();
            c.translate(cx,cy);c.rotate(90*hint.edge+(float)Math.toDegrees(roll));
            // A slight overlap keeps the common seam attached at the rim.
            // Fit the center marker even when the grid fills the phone.
            double theta=roll+hint.edge*Math.PI*.5;
            float dx=(float)Math.sin(theta),dy=-(float)Math.cos(theta);
            float roomX=(dx>0?right-cx:cx-left)/Math.max(.001f,Math.abs(dx));
            float roomY=(dy>0?bottom-cy:cy-top)/Math.max(.001f,Math.abs(dy));
            float room=Math.min(roomX,roomY)-dp*3;
            float depth=span*(.105f+.16f*k);
            float base=Math.min(span*.485f,room-dp*21);
            if(base>span*.33f){
                depth=Math.min(depth,room-base);
                c.translate(0,-base);
                float a=.487f*span;
                pane(c,a,a-.32f*depth,depth,tint,false);
            }
            c.restoreToCount(m);
        }
        // Clamp an upright instruction to the free preview area; this also
        // works when the suggested side extends beyond the camera frame.
        String text=hint.reveal();
        p.setTextSize(Math.min(dp*14,(right-left-dp*70)/text.length()));
        float halfWidth=(p.measureText(text)+dp*64)/2;
        float x=clamp(cx,left+halfWidth+dp*3,right-halfWidth-dp*3);
        float extent=span*.52f*(float)(Math.abs(Math.cos(roll))+Math.abs(Math.sin(roll)));
        boolean below=hint.edge==0||hint.edge!=2&&cy-top<bottom-cy&&cy-extent<top+dp*45;
        float y=clamp(cy+(below?1:-1)*(extent+dp*33),top+dp*24,bottom-dp*24);
        ink(NAVY,0);c.drawRoundRect(x-halfWidth,y-dp*22,x+halfWidth,y+dp*22,dp*13,dp*13,p);
        ink(0xd08fe3ff,dp*1.1f);c.drawRoundRect(x-halfWidth,y-dp*22,x+halfWidth,y+dp*22,dp*13,dp*13,p);
        icon(c,x-halfWidth+dp*24,y,hint.edge,k,tint);
        ink(SKY,0);c.drawText(text,x-halfWidth+dp*48,y-(p.ascent()+p.descent())*.5f,p);
        c.restoreToCount(save);
    }
}
