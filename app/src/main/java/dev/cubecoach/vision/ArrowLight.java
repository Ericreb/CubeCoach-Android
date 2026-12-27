package dev.cubecoach.vision;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;

/** Paint only. Coordinates are local to the existing arrow, so rolling,
 * mirroring or projecting a face also transforms the light trail once. */
final class ArrowLight {
    private final Path spine=new Path(),trail=new Path();
    private final PathMeasure measure=new PathMeasure();
    private final Paint light=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] head=new float[2];
    private final float width,length;
    static float phase(long millis){return (millis%1450)/1450f;}

    ArrowLight(Path path,float thickness){
        spine.set(path);
        measure.setPath(spine,false);
        length=measure.getLength();width=thickness;
        light.setStrokeCap(Paint.Cap.ROUND);
        light.setStrokeJoin(Paint.Join.ROUND);
    }
    void paint(Canvas canvas,float t){
        if(t<=0||t>=1||length<=0)return;
        float opacity=Math.min(1f,Math.min(t*8f,(1f-t)*7f));
        // A short travelling highlight, never a progress bar or a reverse sweep.
        float end=length*Math.min(1f,t*1.12f);
        float tail=length*Math.max(0f,t*1.12f-.29f);
        if(end<=tail||!measure.getPosTan(end,head,null))return;
        light.setStyle(Paint.Style.STROKE);
        for(int i=0;i<7;i++){
            float q=i/7f;
            trail.rewind();
            if(!measure.getSegment(tail+(end-tail)*q,end,trail,true))continue;
            light.setStrokeWidth(width*(.34f+.43f*q));
            light.setColor(0x00ffffff|((int)((38+117*q)*opacity)<<24));
            canvas.drawPath(trail,light);
        }
        light.setStyle(Paint.Style.FILL);
        light.setColor(0x00ffffff|((int)(65*opacity)<<24));
        canvas.drawCircle(head[0],head[1],width*.67f,light);
        light.setColor(0x00ffffff|((int)(255*opacity)<<24));
        canvas.drawCircle(head[0],head[1],width*.41f,light);
    }
}
