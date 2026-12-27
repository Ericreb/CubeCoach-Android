package dev.cubecoach.vision;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.ImageFormat;
import android.hardware.camera2.*;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Size;
import android.util.Range;
import java.nio.ByteBuffer;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicBoolean;

// Camera callbacks, test scene rendering, and the native session all share one queue.
// Never queue a second result behind a UI frame that hasn't been rendered.
final class Feed {
    interface Listener {
        default boolean useTracker(){return true;}
        void frame(int[] pixels,int width,int height,int[] result,int fps);
        default void measured(int[] pixels,int width,int height,int[] result,int fps,Scan prepared,int cameraFps){
            frame(pixels,width,height,result,fps);
        }
        void error(String message);
    }
    final HandlerThread thread=new HandlerThread("cube-frames");
    final Handler ui=new Handler(Looper.getMainLooper()), worker;
    final AtomicBoolean busy=new AtomicBoolean(false);
    private int[] pix=new int[76800],sparePixels=new int[76800];
    private final int[] result=new int[35];
    final int n, display;
    final boolean demo,front;
    final Listener listener;
    final CameraManager manager;
    volatile boolean closed;
    private long ptr,started,blockUntil,turnAt,window;
    private int fps,count,angle,step,pattern,rotation;
    private ImageReader reader;
    private CameraDevice device;
    private CameraCaptureSession capture;
    private boolean failed;
    private Scan prepared,spare;
    private final Optics optics=new Optics();
    private final ModelPose.Meter sensorFrames=new ModelPose.Meter();
    private long lastCapture;
    private int cameraRate=-1,requestedRate;
    private final CameraCaptureSession.CaptureCallback results=new CameraCaptureSession.CaptureCallback(){
        @Override public void onCaptureCompleted(CameraCaptureSession session,CaptureRequest request,TotalCaptureResult result){
            if(closed||session!=capture)return;
            Long ts=result.get(CaptureResult.SENSOR_TIMESTAMP);
            if(ts==null)return;
            sensorFrames.draw(ts);
            cameraRate=sensorFrames.fps(ts);
            lastCapture=SystemClock.elapsedRealtime();
        }
    };
    Feed(Context context,boolean sample,boolean selfie,int order,int displayRotation,Listener l){
        n=order;demo=sample;front=selfie;display=displayRotation;listener=l;
        prepared=new Scan(n);spare=new Scan(n);prepared.follow=spare.follow=true;
        manager=(CameraManager)context.getSystemService(Context.CAMERA_SERVICE);
        thread.start();worker=new Handler(thread.getLooper());
    }
    void start(){
        worker.post(()->{
            if(closed)return;
            ptr=Engine.create();started=window=SystemClock.elapsedRealtime();
            if(demo) tick.run();else open();
        });
    }
    void rotate(int delta){
        worker.post(()->{
            if(step==0 && !closed){
                step=delta;turnAt=SystemClock.elapsedRealtime();
            }
        });
    }
    void obscure(){worker.post(()->blockUntil=SystemClock.elapsedRealtime()+2200);}
    void reset(int turns,boolean restart){
        worker.post(()->{
            if(closed)return;
            if(restart){step=angle=0;blockUntil=0;pattern=(pattern+1)%4;}
            Engine.reset(ptr,turns);
        });
    }
    private final Runnable tick=new Runnable(){
        public void run(){
            if(closed)return;
            if(!busy.get()){
                long now=SystemClock.elapsedRealtime();
                float f=Math.min(1f,(now-turnAt)/540f);
                float a=angle+step*f*f*(3-2*f);
                if(f>=1){angle=(angle+step+4)%4;step=0;}
                double t=(now-started)/1000.;
                Engine.demo(pix,n,(float)(158+27*Math.sin(t*.57)),(float)(122+7*Math.cos(t*.92)),
                    (float)(a*Math.PI/2-.09+.065*Math.sin(t)),now<blockUntil,pattern);
                analyze(320,240);
            }
            worker.postDelayed(this,60);
        }
    };
    private void analyze(int w,int h){
        boolean simple=demo||listener.useTracker();
        if(simple){
            if(!busy.compareAndSet(false,true))return;
            Engine.analyze(ptr,pix,w,h,n,result);
        }else{
            // Overlap YUV, grid and fold work with the previous UI callback.
            // Only one result may be awaiting display. Flow always starts
            // at the last *delivered* frame so a dropped frame costs no motion.
            long processingStart=System.nanoTime();
            prepared.push(pix,w,h,.5f,.5f,.68f,SystemClock.elapsedRealtime());
            Flank side=n==3&&prepared.edge<0?prepared.wide(pix):null;
            if(!busy.compareAndSet(false,true))return;
            optics.read(pix,prepared,side,SystemClock.elapsedRealtime());
            prepared.cameraNanos=System.nanoTime()-processingStart;
            prepared.optics=optics;prepared.requestedFps=requestedRate;
        }
        long now=SystemClock.elapsedRealtime();
        ++count;
        if(now-window>=1000){fps=(int)(1000L*count/(now-window));window=now;count=0;}
        final int frequency=fps,source=now-lastCapture<600?cameraRate:-1;
        final int[] current=pix;
        final Scan ready=simple?null:prepared;
        if(!simple){
            pix=sparePixels;sparePixels=current;
            prepared=spare;spare=ready;
        }
        ui.post(()->{
            try{if(!closed)listener.measured(current,w,h,result,frequency,ready,source);}
            finally{busy.set(false);}
        });
    }
    private void fail(String reason){
        if(closed||failed)return;
        failed=true;
        shutdownCamera();
        ui.post(()->{if(!closed)listener.error(reason);});
    }
    // Ordinary preview sessions only. Never assume a high-speed recording
    // mode is available to a YUV reader, or label a requested rate as real.
    private Range<Integer> choose(CameraCharacteristics info,StreamConfigurationMap map,Size size){
        try{
            Range<Integer>[] ranges=info.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
            long nanos=map.getOutputMinFrameDuration(ImageFormat.YUV_420_888,size);
            Range<Integer> chosen=null;
            if(ranges!=null)for(Range<Integer> r:ranges){
                int hi=r.getUpper();
                if(hi>60||hi<30||nanos>1_010_000_000L/hi)continue;
                if(chosen==null||hi>chosen.getUpper()||
                    hi==chosen.getUpper()&&r.getLower()>chosen.getLower())chosen=r;
            }
            return chosen;
        }catch(RuntimeException unsupported){return null;}
    }
    private void preview(CameraDevice camera,Range<Integer> range) throws CameraAccessException {
        CaptureRequest.Builder b=camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
        b.addTarget(reader.getSurface());
        if(range!=null)b.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,range);
        capture.setRepeatingRequest(b.build(),results,worker);
        requestedRate=range==null?0:range.getUpper();
    }
    @SuppressLint("MissingPermission")
    private void open(){
        try{
            String id=null;
            int facing=front?CameraCharacteristics.LENS_FACING_FRONT:CameraCharacteristics.LENS_FACING_BACK;
            for(String candidate:manager.getCameraIdList()){
                Integer d=manager.getCameraCharacteristics(candidate).get(CameraCharacteristics.LENS_FACING);
                if(d!=null && d==facing){id=candidate;break;}
            }
            if(id==null){fail("未找到这个镜头，请切换镜头");return;}
            CameraCharacteristics info=manager.getCameraCharacteristics(id);
            Integer sensor=info.get(CameraCharacteristics.SENSOR_ORIENTATION);
            rotation=((sensor==null?0:sensor)+(front?display:-display)+360)%360;
            StreamConfigurationMap map=info.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            Size best=null;double lowest=Double.MAX_VALUE;
            if(map!=null) for(Size s:map.getOutputSizes(ImageFormat.YUV_420_888)){
                // Prioritize real-time YUV throughput before distance to VGA.
                // Large or tiny sizes remain eligible for single-size cameras.
                Range<Integer> candidate=choose(info,map,s);
                int rate=candidate==null?0:candidate.getUpper();
                double cost=Math.abs(s.getWidth()-640)+Math.abs(s.getHeight()-480)
                    +Math.abs(s.getWidth()*3-s.getHeight()*4)*.65;
                if(s.getWidth()>=320&&s.getHeight()>=240&&s.getWidth()<=1280&&s.getHeight()<=960)
                    cost-=rate*80;
                if(cost<lowest){best=s;lowest=cost;}
            }
            if(best==null){fail("此镜头没有兼容的视频格式");return;}
            final Range<Integer> range=choose(info,map,best);
            reader=ImageReader.newInstance(best.getWidth(),best.getHeight(),ImageFormat.YUV_420_888,3);
            reader.setOnImageAvailableListener(this::receive,worker);
            manager.openCamera(id,new CameraDevice.StateCallback(){
                public void onOpened(CameraDevice camera){
                    if(closed || failed){camera.close();return;}
                    device=camera;
                    try{
                        camera.createCaptureSession(Collections.singletonList(reader.getSurface()),
                          new CameraCaptureSession.StateCallback(){
                            public void onConfigured(CameraCaptureSession session){
                                if(closed || failed){session.close();return;}
                                capture=session;
                                try{
                                    if(range==null)preview(camera,null);
                                    else try{
                                        preview(camera,range);
                                        if(range.getUpper()>30)worker.postDelayed(()->{
                                            if(closed||failed||capture!=session||lastCapture!=0)return;
                                            try{preview(camera,null);}
                                            catch(Exception ex){fail("镜头无响应，请重新打开");}
                                        },1800);
                                    }
                                    catch(CameraAccessException|IllegalArgumentException rejected){preview(camera,null);}
                                }catch(Exception ex){fail("相机启动失败，请切换镜头或重试");}
                            }
                            public void onConfigureFailed(CameraCaptureSession s){fail("该镜头不支持当前画面设置");}
                        },worker);
                    }catch(Exception ex){fail("相机被占用，请稍后重试");}
                }
                public void onDisconnected(CameraDevice c){c.close();fail("镜头已断开，请重新开启");}
                public void onError(CameraDevice c,int e){c.close();fail("镜头暂不可用，请重试或切换");}
            },worker);
        }catch(Exception ex){fail("无法使用镜头，请检查相机权限");}
    }
    private final ByteBuffer[] data=new ByteBuffer[3];
    private final int[] stride=new int[8];
    private void receive(ImageReader r){
        if(closed || failed || r!=reader)return;
        try(Image img=r.acquireLatestImage()){
            if(img==null||busy.get()&&listener.useTracker()) return;
            Image.Plane[] planes=img.getPlanes();
            for(int i=0;i<3;i++){
                data[i]=planes[i].getBuffer().slice();
                stride[i]=planes[i].getRowStride();
                stride[i+3]=planes[i].getPixelStride();
            }
            stride[6]=img.getWidth();stride[7]=img.getHeight();
            // An upright, unmirrored sensor image keeps turn direction consistent.
            int w=rotation%180==0?320:240,h=76800/w;
            if(Engine.convert(data,stride,rotation,pix,w,h))analyze(w,h);
            else fail("镜头数据格式不兼容，请切换镜头");
        }catch(RuntimeException ex){fail("画面读取失败，请重试");}
    }
    private void shutdownCamera(){
        if(capture!=null){capture.close();capture=null;}
        if(device!=null){device.close();device=null;}
        if(reader!=null){reader.close();reader=null;}
    }
    void close(){
        if(closed)return;
        closed=true;
        worker.post(()->{
            shutdownCamera();
            if(ptr!=0){Engine.destroy(ptr);ptr=0;}
            thread.quitSafely();
        });
    }
}
