package dev.cubecoach.vision;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;

/** Camera-relative guide. The camera image, like the detected grid, is not mirrored. */
final class GuideArrow {
    private static final int INK=0xe4081422, MINT=0xff83ffda, GOLD=0xffffd083;
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrow=new Path();
    private final RectF orbit=new RectF(-318,-318,318,318);
    private final RectF rearArc=new RectF(-443,-552,443,334);
    private final RectF lock=new RectF(-201,10,-160,56);

    GuideArrow(){
        pen.setStrokeCap(Paint.Cap.ROUND);
        pen.setStrokeJoin(Paint.Join.ROUND);
        pen.setTypeface(Typeface.DEFAULT_BOLD);
        pen.setTextAlign(Paint.Align.CENTER);
    }

    // Work in a 1000-unit square. Apply the camera roll exactly once, and only
    // to geometry: the badge stays upright even when the cube is held diagonally.
    void draw(Canvas canvas,float cx,float cy,float side,float roll,int n,int localMove,float phase){
        if(side<=0 || (n!=2&&n!=3) || localMove<0 || localMove>=18)return;
        int face=localMove/3;
        boolean reverse=localMove%3==2,half=localMove%3==1;
        float angle=(float)Math.toDegrees(roll);
        float t=phase-(float)Math.floor(phase);
        int save=canvas.save();
        canvas.translate(cx,cy);
        canvas.scale(side*.001f,side*.001f);
        canvas.rotate(angle);
        if(face==5){
            rear(canvas,n,localMove,angle,t);
        }else if(face==2){
            focus(canvas,480,MINT);
            int base=canvas.save();
            if(reverse)canvas.scale(-1,1);
            arc(canvas,t);
            canvas.restoreToCount(base);
            if(half)badge(canvas,"180°",MINT,angle);
        }else{
            // U sweeps the front top row left, D the bottom row right.
            // Rotating that frame 90° gives R upwards and L downwards.
            boolean vertical=face==1||face==4;
            if(vertical){canvas.rotate(90);angle+=90;}
            int sign=face<3?-1:1;
            float cell=1000f/n;
            int base=canvas.save();
            canvas.translate(0,sign*(500-cell*.5f));
            focus(canvas,cell*.5f-18,MINT);
            canvas.scale(reverse?-sign:sign,1);
            straight(canvas,t);
            canvas.restoreToCount(base);
            if(half){
                canvas.translate(0,-sign*(n==2?180:72));
                badge(canvas,"180°",MINT,angle);
            }
        }
        canvas.restoreToCount(save);
    }

    // One gold arc over the upper edge. The tip and moving highlight
    // encode the same action as the rear-layer animation on the model.
    private void rear(Canvas c,int n,int move,float angle,float t){
        int sweep=RearTurn.screenDegrees(move);
        boolean half=Math.abs(sweep)==180;
        int base=c.save();
        if(sweep>0)c.scale(-1,1);
        float start=half?0:-45, end=start-Math.abs(sweep);
        arrow.rewind();
        arrow.addArc(rearArc,start,end-start);
        double theta=Math.toRadians(end);
        float u=(float)Math.cos(theta),v=(float)Math.sin(theta);
        float x=443*u,y=443*v-109;
        // Tangent along a negative sweep in Canvas coordinates is (v,-u).
        arrow.moveTo(x-90*v+76*u,y+90*u+76*v);
        arrow.lineTo(x,y);
        arrow.lineTo(x-90*v-76*u,y+90*u-76*v);
        stroke(INK,74);c.drawPath(arrow,pen);
        stroke(GOLD,45);c.drawPath(arrow,pen);
        double a=Math.toRadians(start+(end-start)*t);
        pulse(c,443*(float)Math.cos(a),443*(float)Math.sin(a)-109,t);
        c.restoreToCount(base);

        // Keep both lines upright and visibly anchored on the *fixed* face.
        c.rotate(-angle);
        fill(INK);c.drawRoundRect(-238,-114,238,114,48,48,pen);
        stroke(GOLD,6);c.drawRoundRect(-238,-114,238,114,48,48,pen);
        fill(GOLD);pen.setTextSize(86);
        c.drawText(half?"背层 180°":"背层 90°",0,-24,pen);
        stroke(0xfff4f8ff,11);c.drawArc(lock,180,180,false,pen);
        fill(0xfff4f8ff);c.drawRoundRect(-213,32,-148,80,11,11,pen);
        pen.setTextSize(64);c.drawText(n==3?"固定前两层":"固定前一层",46,74,pen);
    }

    private void stroke(int color,float width){
        pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(width);pen.setColor(color);
    }
    private void fill(int color){
        pen.setStyle(Paint.Style.FILL);pen.setColor(color);
    }
    private void focus(Canvas c,float halfHeight,int color){
        fill(0x4006172b);
        c.drawRoundRect(-480,-halfHeight,480,halfHeight,45,45,pen);
        stroke(INK,22);
        c.drawRoundRect(-480,-halfHeight,480,halfHeight,45,45,pen);
        stroke(color,11);
        c.drawRoundRect(-480,-halfHeight,480,halfHeight,45,45,pen);
    }
    private void badge(Canvas c,String text,int color,float angle){
        c.rotate(-angle);
        pen.setTextSize(84);
        float w=pen.measureText(text)*.5f+46;
        fill(INK);
        c.drawRoundRect(-w,-78,w,78,78,78,pen);
        stroke(color,6);
        c.drawRoundRect(-w,-78,w,78,78,78,pen);
        fill(color);
        c.drawText(text,0,-(pen.ascent()+pen.descent())*.5f,pen);
    }

    private void render(Canvas c){
        stroke(INK,76);c.drawPath(arrow,pen);
        stroke(MINT,46);c.drawPath(arrow,pen);
    }
    private void pulse(Canvas c,float x,float y,float t){
        // The guide stays readable when the animation is stopped. The small
        // highlight repeats without ever moving opposite to the chosen turn.
        float strength=Math.min(1f,Math.min(t,1f-t)*6);
        fill(0x00ffffff|((int)(255*strength)<<24));
        c.drawCircle(x,y,19,pen);
    }
    private void straight(Canvas c,float t){
        arrow.rewind();
        arrow.moveTo(-361,0);
        arrow.lineTo(361,0);
        arrow.moveTo(266,-82);
        arrow.lineTo(361,0);
        arrow.lineTo(266,82);
        render(c);
        pulse(c,-361+722*t,0,t);
    }
    private void arc(Canvas c,float t){
        // End at the leftmost point of the orbit. In Canvas coordinates a
        // positive sweep is clockwise and the tangent there points upwards.
        arrow.rewind();
        arrow.addArc(orbit,-96,276);
        arrow.moveTo(-381,112);
        arrow.lineTo(-318,0);
        arrow.lineTo(-218,71);
        render(c);
        double a=Math.toRadians(-96+276*t);
        pulse(c,318*(float)Math.cos(a),318*(float)Math.sin(a),t);
    }
}
