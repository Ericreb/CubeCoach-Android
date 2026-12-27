package dev.cubecoach.replay;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.widget.TextView;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.ArrayList;

/** Installed separately on the test emulator, never packaged with the app.
 * The pixel source replaces only the camera. Use the real frame listener,
 * vision engine, auto-save, solver, pose matcher, and rendered views. */
public final class FrameTest extends Instrumentation {
    private static final String PKG="dev.cubecoach.vision",TAG="GuideTest";
    private static final String SIX="UUUUUUFFFRRRFRRRFFDDDDFLDDDBRBBDRLDRLLLFLLFLLBBBBBUUBU";
    private static final String FIELD="OYYOWYOGB"+"RRRRRRRRR"+"GYWBGBWWY"+"GGBBYWBOW"+"YGYYOWOOO"+"GBBGBOGWW";
    private static final String LONG="BFRRUUFBUFBBURLULBDDLBFLRDFBLRDDBDRDUDLULRRFDURLFBFLUF";
    private static final int[] PALETTE={0xf0f0ee,0xe22037,0x19bf65,0xfcd122,0xe46415,0x214fcf};
    private final int[] pixels=new int[240*320],raw=new int[35];
    private final byte[] cube=new byte[54];
    private Bundle params;
    private Activity a;
    private Object guide;
    private Method frame,turn,measure,push,wide;
    private Class<?> scan;
    private final ArrayList<int[]> frames=new ArrayList<>();
    private final ArrayList<Object> measured=new ArrayList<>();
    private Object current;
    // Replay the same prepared measurement as Feed for a repeated image.
    // Cache by all pixels, never by labels, expected step or camera angle.
    // A slow emulator may otherwise stall for >500 ms between identical
    // frames just doing the synchronous two-plane pixel search on the UI.
    private void prepareFrame()throws Exception{
        if(scan==null)return;
        for(int j=0;j<frames.size();j++)if(Arrays.equals(frames.get(j),pixels)){
            current=measured.get(j);return;
        }
        long t=SystemClock.elapsedRealtime();
        java.lang.reflect.Constructor<?> create=scan.getDeclaredConstructor(int.class);
        create.setAccessible(true);
        current=create.newInstance(3);
        field(current,"follow").setBoolean(current,true);
        push.invoke(current,pixels,240,320,.5f,.5f,.68f,t);
        if((Integer)get(current,"edge")<0)wide.invoke(current,pixels);
        frames.add(pixels.clone());measured.add(current);
        Log.i(TAG,"Prepared "+frames.size()+" in "+(SystemClock.elapsedRealtime()-t)+"ms");
    }
    private void deliver()throws Exception{
        if(scan==null)frame.invoke(a,pixels,240,320,raw,10);
        else measure.invoke(a,pixels,240,320,raw,0,current,-1);
    }

    @Override public void onCreate(Bundle b){params=b==null?new Bundle():b;start();}
    private interface Step {void run()throws Exception;}
    private void sync(Step step)throws Exception{
        Throwable[] e={null};
        runOnMainSync(()->{try{step.run();}catch(Throwable err){e[0]=err;}});
        if(e[0]!=null)throw new Exception("UI",e[0]);
    }
    private Field field(Object x,String key)throws Exception{
        Field f=x.getClass().getDeclaredField(key);f.setAccessible(true);return f;
    }
    private Object get(Object x,String key)throws Exception{return field(x,key).get(x);}
    private Method method(Class<?> c,String key,Class<?>... signature)throws Exception{
        Method m=c.getDeclaredMethod(key,signature);m.setAccessible(true);return m;
    }
    private void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private void setup(boolean longer)throws Exception{
        boolean fieldCase=params.containsKey("field");
        for(int i=0;i<54;i++)cube[i]=(byte)(fieldCase?"WRGYOB".indexOf(FIELD.charAt(i)):
            "URFDLB".indexOf((longer?LONG:SIX).charAt(i)));
        Intent intent=new Intent(Intent.ACTION_MAIN).setClassName(PKG+".lab",PKG+".InputActivity")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK)
            .putExtra("camera",false).putExtra("n",3).putExtra("cube",cube.clone());
        a=startActivitySync(intent);waitForIdleSync();
        frame=method(a.getClass(),"frame",int[].class,int.class,int.class,int[].class,int.class);
        if(params.containsKey("prepared")){
            scan=a.getClassLoader().loadClass(PKG+".Scan");
            measure=method(a.getClass(),"measured",int[].class,int.class,int.class,int[].class,int.class,scan,int.class);
            push=method(scan,"push",int[].class,int.class,int.class,float.class,float.class,float.class,long.class);
            wide=method(scan,"wide",int[].class);
        }
        turn=method(a.getClassLoader().loadClass(PKG+".Puzzle"),"turn",int.class,byte[].class,int.class);
        sync(()->{
            byte[] initial= cube.clone();
            int missing=fieldCase?1:2;
            Arrays.fill(initial,9*missing,9*missing+9,(byte)-1);initial[9*missing+4]=(byte)missing;
            field(a,"state").set(a,initial);
            field(a,"video").setBoolean(a,true);method(a.getClass(),"refresh").invoke(a);
        });
    }
    private void draw(int f,int quarter){
        int[] map=new int[9];
        if(f>=0)for(int i=0;i<9;i++){
            int at=i;for(int r=0;r<quarter;r++)at=(at%3)*3+2-at/3;
            map[at]=cube[f*9+i];
        }
        for(int y=0;y<320;y++)for(int x=0;x<240;x++){
            float a=(x-120)/50f+1.5f,b=(y-160)/50f+1.5f;
            int rgb=0x483a34;
            if(f>=0&&a>=0&&a<3&&b>=0&&b<3){
                int col=(int)a,row=(int)b;
                double u=Math.max(0,Math.abs(a-col-.5)-.37);
                double v=Math.max(0,Math.abs(b-row-.5)-.37);
                rgb=u*u+v*v>.013?0x111416:PALETTE[map[row*3+col]];
            }
            pixels[x+240*y]=0xff000000|rgb;
        }
    }
    // Inverse pinhole projection. The right neighbor of the rolled orange
    // face is blue. No solver or tracker state is injected into the Activity.
    private void drawTilt(double degrees){
        double a=Math.toRadians(degrees),c=Math.cos(a),s=Math.sin(a),d=2.85;
        for(int j=0;j<320;j++)for(int i=0;i<240;i++){
            double u=(j-160)/313.0,v=(i-120)/313.0;
            double p=(d*c-.5)/(c+s*v),q=(d*s-.5)/(s-c*v);
            double x=3*(u*p+.5),y=3*(.5-(c*v*p+s*(d-p)));
            boolean right=x<0||x>=3||y<0||y>=3;
            if(right){x=3*(u*q+.5);y=3*(.5-s*v*q+c*(d-q));}
            int ink=0x49352a;
            if(x>=0&&x<3&&y>=0&&y<3){
                int k=3*(2-(int)x)+(int)y;
                int color=PALETTE[cube[(right?45:36)+k]];
                double r=Math.max(0,Math.abs(x-(int)x-.5)-.37),t=Math.max(0,Math.abs(y-(int)y-.5)-.37);
                ink=r*r+t*t>.013?0x13161c:right?((color&0xfcfcfc)>>>2)*3:color;
            }
            pixels[i+j*240]=ink|0xff000000;
        }
    }
    // Pixel replay only. Optionally deliver a stationary sequence within
    // one UI dispatch when the emulator cannot render even 2 frames/s.
    // Leave the real clock, safety gaps, state machine and votes intact.
    private void sequence(int count,boolean[] done,Step step)throws Exception{
        int width=params.containsKey("batch")?8:1;
        for(int i=0;i<count&&!done[0];i+=width){
            int batch=Math.min(width,count-i);
            sync(()->{
                for(int j=0;j<batch&&!done[0];j++){
                    long t=SystemClock.elapsedRealtime();
                    step.run();
                    if(!done[0]&&batch>1)SystemClock.sleep(Math.max(1,95+t-SystemClock.elapsedRealtime()));
                }
            });
            if(batch==1)SystemClock.sleep(108);
        }
    }
    private void show(int f,int quarter,int count)throws Exception{
        draw(f,quarter);prepareFrame();
        sequence(count,new boolean[1],this::deliver);
    }
    // Read the cue on the UI thread immediately after the accepted frame.
    // On a software emulator e.g. screencap can take longer than the camera
    // continuity timeout. A following frame may correctly hide the arrow.
    // Do not patch application clocks, votes or the tracker's internal state.
    private void observe(int f,int quarter,int step,int cue,int other)throws Exception{
        draw(f,quarter);prepareFrame();
        boolean[] seen={false};
        sequence(55,seen,()->{
                deliver();
                int index=(Integer)get(guide,"idx");
                check(index<=step,"double count");
                int actual=(Integer)get(guide,"shown");
                check(actual<0||actual==cue,"wrong arrow "+actual+" expected "+cue);
                check((Integer)get(guide,"other")<0||(Integer)get(guide,"other")==other,"wrong off-plan turn");
                seen[0]=index==step&&actual==cue&&(Integer)get(guide,"other")==other;
                int[] route=(int[])get(guide,"path");
                if(step<route.length&&cue<0)seen[0]&=(Integer)get(get(guide,"sight"),"goal")>=0;
        });
        if(!seen[0])sync(()->log("TIMEOUT"));
        check(seen[0],"cue timeout at step "+step+" wanted "+cue+" off-plan "+other);
    }
    private void log(String label)throws Exception{
        String s=label;
        for(String key:new String[]{"remaining","notation","status","hint","comparison","metrics"})
            s+=" "+((TextView)get(guide,key)).getText();
        Log.i(TAG,s);
    }
    // Test app only. Export a rendered Android view of a synthetic scene
    // on explicit request, never when running the ordinary tests.
    private void snapshot(String name)throws Exception{
        if(!params.containsKey("panels"))return;
        SystemClock.sleep(850);
        final android.graphics.Bitmap[] image={null};
        sync(()->{
            android.view.View root=(android.view.View)guide;
            image[0]=android.graphics.Bitmap.createBitmap(root.getWidth(),root.getHeight(),
                android.graphics.Bitmap.Config.ARGB_8888);
            root.draw(new android.graphics.Canvas(image[0]));
        });
        java.io.File target=new java.io.File(a.getExternalFilesDir(null),name+".png");
        try(java.io.FileOutputStream out=new java.io.FileOutputStream(target)){
            check(image[0].compress(android.graphics.Bitmap.CompressFormat.PNG,100,out),"failed snapshot");
        }
        image[0].recycle();
        Log.i(TAG,"snapshot "+target);
    }
    private void runPractice()throws Exception{
        boolean longer=params.containsKey("long");
        setup(longer);
        for(int i=0;i<5&&guide==null;i++){
            show(params.containsKey("field")?1:2,0,10);
            sync(()->{guide=get(a,"guide");if(guide==null)Log.i(TAG,"scanning "+((TextView)get(a,"info")).getText()+
                " "+((TextView)get(a,"metrics")).getText()+" streak "+get(get(a,"scan"),"streak"));});
        }
        check(guide!=null,"guide did not open automatically");
        final int[][] answer={null};
        for(int i=0;i<400&&answer[0]==null;i++){
            sync(()->answer[0]=(int[])get(guide,"path"));
            SystemClock.sleep(200);
        }
        check(answer[0]!=null,"missing solution");
        Log.i(TAG,"AUTO "+Arrays.toString(answer[0]));
        if(params.containsKey("field")){
            check(answer[0].length==18&&answer[0][0]==15,"field route");
            // Orange upright per the original photo. First stable live view
            // selects the route. Turning the red rear layer cannot change
            // a single orange-face pixel. A brief right tilt reveals it.
            observe(4,2,0,12,-1);
            sync(()->{
                log("ORANGE");
                int[] chosen=(int[])get(guide,"path");
                check(chosen.length==19&&chosen[0]==6&&chosen[1]==3,"no grip-aware route");
            });
            turn.invoke(null,3,cube,6);
            observe(4,2,1,15,-1);
            sync(()->{log("BACK");check((Integer)get(get(guide,"follow"),"edge")==1,"expected right tilt");});
            sync(()->{
                check((Integer)get(get(guide,"guidance"),"phase")==0,"tilt shown during rear cue");
                check(((TextView)get(guide,"status")).getText().toString().contains("背层上沿向左"),"B action");
            });
            snapshot("rear");
            show(-1,0,4);
            sync(()->{log("COVERED");check((Integer)get(guide,"shown")==-1,"stale cue");});
            turn.invoke(null,3,cube,3);
            show(4,2,7);
            sync(()->{log("TILT");check((Integer)get(guide,"idx")==1,"blind back count");});
            sync(()->{
                Object hint=get(guide,"guidance");
                check((Integer)get(hint,"phase")==2,"missing tilt overlay");
                check((Integer)get(hint,"edge")==1&&(Integer)get(hint,"center")==5,"wrong tilt color");
            });
            snapshot("tilt");
            boolean equal=params.containsKey("equal");
            int[][] views=new int[2][];
            Object[] readings=new Object[2];
            for(int j=0;j<2;j++){
                drawTilt(equal?44+2*j:27);prepareFrame();
                views[j]=pixels.clone();readings[j]=current;
            }
            boolean[] accepted={false};
            int[] index={0};
            sequence(50,accepted,()->{
                int j=index[0]++%2;
                System.arraycopy(views[j],0,pixels,0,pixels.length);
                current=readings[j];deliver();
                accepted[0]=(Integer)get(guide,"idx")==2;
            });
            check(accepted[0],"tilt missed");
            if(equal){
                boolean[] aligned={false};
                drawTilt(45);prepareFrame();
                sequence(55,aligned,()->{
                        deliver();
                        check((Integer)get(guide,"idx")==2,"counted twice");
                        int move=(Integer)get(guide,"shown");
                        check(move<0||move==4,"changed grip on crossover: "+move);
                        aligned[0]=move==4&&get(guide,"mainQuad")!=null;
                });
                check(aligned[0],"expected next projected arrow");
                sync(()->{
                    TextView meter=(TextView)get(guide,"metrics");
                    check(meter.getText().toString().contains("绘制"),"missing display statistics");
                    check(meter.performClick()&&meter.getText().toString().contains("目标"),"pose meter");
                    Log.i(TAG,"DETAIL "+meter.getText());
                    check(meter.performClick()&&meter.getText().toString().contains("相机"),"source meter");
                    log("DUAL");
                    check(Arrays.equals((byte[])get(guide,"state"),cube),"dual state");
                });
                snapshot("dual");
                SystemClock.sleep(Integer.parseInt(params.getString("screenshot","0"))*1000L);
            }
            observe(4,2,2,4,-1);
            sync(()->{log("NEXT");check(Arrays.equals((byte[])get(guide,"state"),cube),"verified state");});
            return;
        }
        if(longer){
            observe(5,0,0,3,-1);
            sync(()->{
                log("LONG");
                check(answer[0].length==20,"comparison did not choose the shorter plan");
                check((Integer)get(guide,"offer")==5,"no alternate first move");
                int[][] choices=(int[][])get(guide,"choices");
                check(choices[5].length==23,"wrong alternate count");
            });
            return;
        }
        check(Arrays.equals(answer[0],new int[]{3,0,12,8,2,5}),"initial solution");
        observe(2,0,0,3,-1);
        sync(()->{log("FIRST");check((Integer)get(guide,"shown")==3,"R arrow");});
        SystemClock.sleep(3200);
        show(-1,0,4);
        sync(()->check((Integer)get(guide,"shown")==-1,"stale arrow"));
        observe(2,1,0,9,-1);
        sync(()->{log("ROLL");check((Integer)get(guide,"shown")==9,"D arrow after CW grip");});
        SystemClock.sleep(1800);
        observe(4,0,0,15,-1);
        sync(()->{log("FLIP");check((Integer)get(guide,"idx")==0,"grip counted as a turn");});
        observe(2,0,0,3,-1);
        turn.invoke(null,3,cube,5);observe(2,0,0,4,5);
        sync(()->{log("OFF");check((Integer)get(guide,"idx")==0&&(Integer)get(guide,"other")==5,"wrong turn accepted");});
        turn.invoke(null,3,cube,3);observe(2,0,0,3,-1);
        for(int i=0;i<answer[0].length;i++){
            int m=answer[0][i],f=m/3==2?1:2;
            if(i==3){
                observe(2,3,3,-1,-1);
                observe(1,0,3,14,-1);
                sync(()->{log("FRONT");check((Integer)get(guide,"shown")==14,"front turn repeated");});
            }
            turn.invoke(null,3,cube,m);
            observe(f,0,i+1,new int[]{0,12,8,2,5,-1}[i],-1);
            final int step=i+1;
            sync(()->{log("TURN "+step);check((Integer)get(guide,"idx")==step,"failed step "+step);
                check(Arrays.equals((byte[])get(guide,"state"),cube),"cube mismatch");});
        }
    }
    @Override public void onStart(){
        Bundle out=new Bundle();int status=Activity.RESULT_OK;
        try{
            runPractice();Log.i(TAG,"PASS");out.putString("stream","PASS");
        }catch(Throwable e){
            Log.e(TAG,"FAILED",e);out.putString("stream",Log.getStackTraceString(e));status=Activity.RESULT_CANCELED;
        }
        sendStatus(1,out);
        SystemClock.sleep(Integer.parseInt(params.getString("hold","15"))*1000L);
        finish(status,out);
    }
}
