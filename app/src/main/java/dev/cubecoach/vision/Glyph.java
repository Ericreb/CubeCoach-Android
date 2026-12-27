package dev.cubecoach.vision;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Native vector marks, drawn on a common 24-unit grid. */
final class Glyph extends Drawable {
    private final String name;
    private final int size;
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    Glyph(String key,int ink,int pixels){
        name=key;size=pixels;pen.setColor(ink);
        pen.setStrokeCap(Paint.Cap.ROUND);pen.setStrokeJoin(Paint.Join.ROUND);
    }
    @Override public int getIntrinsicWidth(){return size;}
    @Override public int getIntrinsicHeight(){return size;}
    @Override public void setAlpha(int a){pen.setAlpha(a);invalidateSelf();}
    @Override public void setColorFilter(ColorFilter f){pen.setColorFilter(f);invalidateSelf();}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    private void line(Canvas c,float...p){
        path.rewind();path.moveTo(p[0],p[1]);
        for(int i=2;i<p.length;i+=2)path.lineTo(p[i],p[i+1]);
        c.drawPath(path,pen);
    }
    @Override public void draw(Canvas c){
        Rect r=getBounds();c.save();c.translate(r.left,r.top);c.scale(r.width()/24f,r.height()/24f);
        pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(1.85f);
        switch(name){
            case "back":line(c,15,5,8,12,15,19);break;
            case "forward":line(c,9,5,16,12,9,19);break;
            case "close":line(c,6,6,18,18);line(c,6,18,18,6);break;
            case "more":
                pen.setStyle(Paint.Style.FILL);
                for(int x=5;x<=19;x+=7)c.drawCircle(x,12,1.7f,pen);break;
            case "undo":case "redo":
                if(name.equals("redo")){c.translate(24,0);c.scale(-1,1);}
                line(c,8,4,3,9,8,14);path.rewind();path.moveTo(4,9);path.lineTo(14,9);
                path.cubicTo(23,9,23,20,14,20);path.lineTo(10,20);c.drawPath(path,pen);break;
            case "box":
                line(c,12,2,21,7,21,17,12,22,3,17,3,7,12,2);
                line(c,3,7,12,12,21,7);line(c,12,12,12,22);break;
            case "reset":case "scan":
                for(int i=0;i<4;i++){
                    path.rewind();path.moveTo(3,8);path.lineTo(3,6);path.quadTo(3,3,6,3);
                    path.lineTo(8,3);c.drawPath(path,pen);c.rotate(90,12,12);
                }
                if(name.equals("scan"))line(c,2,12,22,12);
                break;
            case "prev":case "next":
                if(name.equals("prev")){c.translate(24,0);c.scale(-1,1);}
                line(c,18,5,18,19);line(c,6,5,14,12,6,19,6,5);break;
            case "shuffle":
                line(c,3,6,6,6,9,9);line(c,15,15,18,18,21,18);
                line(c,3,18,6,18,17,6,21,6);line(c,18,3,21,6,18,9);
                line(c,18,15,21,18,18,21);break;
            case "play":
                pen.setStyle(Paint.Style.FILL);line(c,6,3,21,12,6,21,6,3);break;
            case "pause":pen.setStrokeWidth(3.4f);line(c,8,5,8,19);line(c,16,5,16,19);break;
            case "camera":
                line(c,2,7,7,7,9,4,15,4,17,7,22,7,22,20,2,20,2,7);
                c.drawCircle(12,13,4,pen);break;
            default:c.drawCircle(12,12,5,pen);
        }
        c.restore();
    }
}
