package dev.cubecoach.vision;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import java.util.Arrays;
import java.util.Comparator;

import static dev.cubecoach.vision.Puzzle.*;

// Perspective scene with separate plastic faces for every cubie. Geometry uses
// the same right-handed world and face bases as the independent C++ move map.
final class CubeView extends View {
    interface Listener {void select(int face);}
    Listener listener;
    interface Twist {void apply(int m);}
    Twist twist;
    boolean allowTurn;
    Runnable onGrip;
    private Surface touch;
    private boolean turned;
    private float yaw=.61f,pitch=.47f, angle;
    private int n=3, move=-1,selected=-1;
    private byte[] cells;
    private float x0,y0;
    private boolean swiped;
    private float cy,sy,cp,sp,ct,st,midX,midY,scale;
    private static final float EYE=8.6f;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private final RectF bounds=new RectF();
    private final float[] pt=new float[3],normalTmp=new float[3];
    private final Surface[] surfaces=new Surface[162];
    private final Comparator<Surface> order=(l,r)->Float.compare(l.depth,r.depth);
    private int visible=0;
    private Shader shadow;
    private final float dp;
    private static final class Surface {
        final float[] x=new float[4], y=new float[4];
        float depth,light; int color,face,col,row; boolean selected;
        boolean contains(float a,float b){
            boolean hit=false;
            for(int i=0,j=3;i<4;j=i++)if((y[i]>b)!=(y[j]>b) &&
                a<(x[j]-x[i])*(b-y[i])/(y[j]-y[i])+x[i])hit=!hit;
            return hit;
        }
    }
    CubeView(Context c){
        super(c);dp=getResources().getDisplayMetrics().density;
        for(int i=0;i<surfaces.length;i++)surfaces[i]=new Surface();
        setContentDescription("立体魔方。划外排拧层，拖空白处换视角，点面选择转层。");
        setClickable(true);
    }
    void set(int n,byte[] state){this.n=n;cells=state;move=-1;angle=0;invalidate();}
    void highlight(int face){selected=face;invalidate();}
    void pose(int m,float k){
        move=m;angle=m<0?0:(float)(Math.PI*.5*k*(m%3==0?-1:m%3==1?-2:1));
        invalidate();
    }
    void view(float horizontal,float vertical){yaw=horizontal;pitch=vertical;invalidate();}
    float yaw(){return yaw;} float pitch(){return pitch;}
    @Override public boolean onTouchEvent(MotionEvent e){
        float x=e.getX(),y=e.getY();
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                x0=x;y0=y;swiped=turned=false;touch=null;
                if(allowTurn&&onGrip!=null&&cells!=null&&scale>0){
                    // Finish the current turn before hit-testing. Otherwise a
                    // swipe on the moving layer can select the wrong sticker.
                    for(int i=visible-1;i>=0;i--)if(surfaces[i].contains(x,y)){
                        onGrip.run();geometry();break;
                    }
                }
                if(allowTurn&&move<0){
                    for(int i=visible-1;i>=0;i--){
                        Surface p=surfaces[i];
                        if(p.color>=0 && p.contains(x,y)){touch=p;break;}
                    }
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                float dx=x-x0,dy=y-y0;
                if(turned)return true;
                if(!swiped&&dx*dx+dy*dy<(touch==null?16:144)*dp*dp)return true;
                if(!swiped&&touch!=null&&twist!=null&&allowTurn&&move<0){
                    int m=gesture(touch,dx,dy);
                    if(m>=0){
                        swiped=turned=true;twist.apply(m);return true;
                    }
                }
                swiped=true;
                yaw-=dx*3.45f/getWidth();
                pitch=Math.max(-1.55f,Math.min(1.55f,pitch+dy*3.2f/getHeight()));
                x0=x;y0=y;invalidate();return true;
            case MotionEvent.ACTION_UP:
                if(!swiped&&touch!=null&&listener!=null&&move<0){
                    for(int i=visible-1;i>=0;i--)if(surfaces[i].color>=0 && surfaces[i].contains(x,y)){
                        listener.select(surfaces[i].face);break;
                    }
                    performClick();
                }
                getParent().requestDisallowInterceptTouchEvent(false);return true;
            case MotionEvent.ACTION_CANCEL:
                touch=null;swiped=true;
                getParent().requestDisallowInterceptTouchEvent(false);return true;
            default:return true;
        }
    }
    private int gesture(Surface s,float dx,float dy){
        float[] x=s.x,y=s.y;
        float ux=(x[1]-x[0]+x[2]-x[3])*.5f,uy=(y[1]-y[0]+y[2]-y[3])*.5f;
        float vx=(x[3]-x[0]+x[2]-x[1])*.5f,vy=(y[3]-y[0]+y[2]-y[1])*.5f;
        float det=ux*vy-uy*vx;
        if(Math.abs(det)<dp*dp*48)return -1;
        float h=(dx*vy-dy*vx)/det,v=(dy*ux-dx*uy)/det;
        if(Math.max(Math.abs(h),Math.abs(v))<1.15f*Math.min(Math.abs(h),Math.abs(v)))return -1;
        boolean horizontal=Math.abs(h)>Math.abs(v);
        return Puzzle.swipe(n,s.face,s.col,s.row,horizontal,(horizontal?h:v)>0?1:-1);
    }
    @Override public boolean performClick(){super.performClick();return true;}
    private void transform(float x,float y,float z,boolean turning,float[] result){
        if(turning){
            int[] a=AX[move/3];
            float d=(x*a[0]+y*a[1]+z*a[2])*(1-ct);
            float nx=x*ct+st*(a[1]*z-a[2]*y)+a[0]*d;
            float ny=y*ct+st*(a[2]*x-a[0]*z)+a[1]*d;
            z=z*ct+st*(a[0]*y-a[1]*x)+a[2]*d;x=nx;y=ny;
        }
        float q=sy*x+cy*z;
        result[0]=cy*x-sy*z;result[1]=cp*y-sp*q;result[2]=sp*y+cp*q;
    }
    private static int dot(int x,int y,int z,int[] a){return x*a[0]+y*a[1]+z*a[2];}
    private void geometry(){
        cy=(float)Math.cos(yaw);sy=(float)Math.sin(yaw);
        cp=(float)Math.cos(pitch);sp=(float)Math.sin(pitch);
        ct=(float)Math.cos(angle);st=(float)Math.sin(angle);
        visible=0;
        int m=n-1;
        for(int i=-m;i<=m;i+=2)for(int j=-m;j<=m;j+=2)for(int k=-m;k<=m;k+=2){
            boolean slice=move>=0&&dot(i,j,k,AX[move/3])==m;
            boolean focused=move<0&&selected>=0&&dot(i,j,k,AX[selected])==m;
            for(int f=0;f<6;f++){
                int[] a=AX[f],u=Puzzle.X[f],v=Puzzle.Y[f];
                boolean external=dot(i,j,k,a)==m;
                if(!external){
                    if(move<0)continue;
                    // Only the moving / stationary boundary can expose inner plastic.
                    boolean next=dot(i+2*a[0],j+2*a[1],k+2*a[2],AX[move/3])==m;
                    if(slice==next)continue;
                }
                transform(a[0],a[1],a[2],slice,normalTmp);
                float depth=normalTmp[2];
                if(depth*EYE<=(dot(i,j,k,a)+1f)/n)continue;
                Surface poly=surfaces[visible++];poly.face=f;
                poly.light=.91f+.09f*normalTmp[1]-.078f*normalTmp[0]+.04f*depth;
                poly.row=(dot(i,j,k,v)+m)/2;
                poly.col=(dot(i,j,k,u)+m)/2;
                poly.color=external?cells[f*n*n+poly.row*n+poly.col]:-1;
                poly.selected=focused||slice;poly.depth=0;
                for(int corner=0;corner<4;corner++){
                    float h=corner==1||corner==2?1:-1,g=corner>=2?1:-1;
                    transform((i+a[0]+u[0]*h+v[0]*g)/n,(j+a[1]+u[1]*h+v[1]*g)/n,
                              (k+a[2]+u[2]*h+v[2]*g)/n,slice,pt);
                    float q=scale*EYE/(EYE-pt[2]);
                    poly.x[corner]=midX+q*pt[0];poly.y[corner]=midY-q*pt[1];poly.depth+=pt[2];
                }
            }
        }
        Arrays.sort(surfaces,0,visible,order);
    }
    private static int shade(int c,float k){
        return Color.rgb(Math.min(255,(int)(Color.red(c)*k)),
                         Math.min(255,(int)(Color.green(c)*k)),
                         Math.min(255,(int)(Color.blue(c)*k)));
    }
    private void shape(Surface s,float factor,float radius){
        float[] x=s.x,y=s.y;
        float cx=(x[0]+x[1]+x[2]+x[3])*.25f,cy=(y[0]+y[1]+y[2]+y[3])*.25f;
        path.rewind();
        for(int a=0;a<4;a++){
            int last=(a+3)%4,next=(a+1)%4;
            float px=cx+(x[a]-cx)*factor,py=cy+(y[a]-cy)*factor;
            float ix=px+(x[last]-x[a])*radius,iy=py+(y[last]-y[a])*radius;
            if(a==0)path.moveTo(ix,iy);else path.lineTo(ix,iy);
            path.quadTo(px,py,px+(x[next]-x[a])*radius,py+(y[next]-y[a])*radius);
        }
        path.close();
    }
    private void face(Canvas c,Surface s){
        paint.setStyle(Paint.Style.FILL);paint.setColor(0xff080e19);
        shape(s,1.014f,.042f);c.drawPath(path,paint);
        if(s.color<0){
            shape(s,.91f,.11f);paint.setColor(0xff192333);c.drawPath(path,paint);return;
        }
        float light=s.light*(selected>=0&&move<0&&!s.selected?.84f:1);
        int ink=INK[s.color];
        shape(s,.928f,.109f);paint.setColor(shade(ink,light*.60f));c.drawPath(path,paint);
        shape(s,.883f,.10f);paint.setColor(shade(ink,light));c.drawPath(path,paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(s.selected?1.45f*dp:.72f*dp);
        paint.setColor(s.selected?0xd0ffffff:0x45ffffff);c.drawPath(path,paint);
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        shadow=new RadialGradient(0,0,1,new int[]{0xa200030d,0x6700030d,0x0000030d},
                new float[]{0,.48f,1},Shader.TileMode.CLAMP);
    }
    @Override protected void onDraw(Canvas c){
        if(cells==null||getWidth()<2||getHeight()<2)return;
        midX=getWidth()*.5f;midY=getHeight()*.49f;
        scale=Math.min(getWidth()/3.72f,getHeight()/3.83f);
        c.save();c.translate(midX,midY+scale*1.55f);c.scale(1.45f*scale,.24f*scale);
        paint.setStyle(Paint.Style.FILL);paint.setShader(shadow);
        bounds.set(-1,-1,1,1);c.drawOval(bounds,paint);paint.setShader(null);c.restore();
        geometry();
        for(int i=0;i<visible;i++)face(c,surfaces[i]);
    }
}
