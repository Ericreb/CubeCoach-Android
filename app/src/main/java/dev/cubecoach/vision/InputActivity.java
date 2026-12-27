package dev.cubecoach.vision;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.app.AlertDialog;
import android.graphics.*;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import java.util.Arrays;

public final class InputActivity extends Ui implements Feed.Listener {
    private static final int[] ABOVE={5,0,0,2,0,0}, RIGHT={1,5,1,1,2,4};
    private static final float[] SIZES={.68f,.82f,.54f};
    private static final int GOLD=0xffffc464;
    private byte[] state,source,previousFace,original;
    private int n,face=2,chosen=0,size,latest=-1;
    private float cx=.5f,cy=.5f;
    private final TextView[] tabs=new TextView[6],palette=new TextView[6];
    private TextView title,load,clear,info,orientation,read,shoot,flip,fill,autoButton,save;
    private LinearLayout colors,cameraBar,lower,end;
    private Board board;
    private Scan scan;
    private final SolidCapture solidCapture=new SolidCapture();
    private final CaptureFusion fusion=new CaptureFusion();
    private LiveCube model;
    private MetricsBar metrics;
    private ScanPose pose;
    private final VisualPose livePose=new VisualPose();
    private LinearLayout summary;
    private TextView viewed,modeText,progress,progressLabel,frameMode,followingHint;
    private final MiniFace[] chips=new MiniFace[6];
    private LinearLayout manualBar,film;
    private int focus=-1;
    private byte[] unaligned;
    private boolean accepted;
    private String adjusted;
    private FaceAlignment pending;
    private Feed feed;
    private FrameLayout stack;
    private LinearLayout editor;
    private Practice guide;
    private boolean requestGuide,inReview;
    private int lastUp=-1,upStreak;
    private byte[] pairChoice;
    private int pairCount;
    private TextView solveButton;
    private boolean front,video,live,requesting,auto=true,dialog,drag;
    private long savedAt;
    private String error,lastMessage;
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        // Ask for the normal display cadence or faster when already active.
        WindowManager.LayoutParams params=getWindow().getAttributes();
        params.preferredRefreshRate=Math.max(60f,getWindowManager().getDefaultDisplay().getRefreshRate());
        getWindow().setAttributes(params);
        n=getIntent().getIntExtra("n",3);
        if(n!=2&&n!=3)n=3;
        source=getIntent().getByteArrayExtra("cube");
        if(source==null||source.length!=6*n*n)source=Puzzle.clean(n);
        state=new byte[6*n*n];scan=new Scan(n);scan.follow=true;pose=new ScanPose(n);blank();
        video=getIntent().getBooleanExtra("camera",false);
        if(saved!=null){
            face=saved.getInt("face");chosen=saved.getInt("color");state=saved.getByteArray("state");
            front=saved.getBoolean("front");video=saved.getBoolean("video");size=saved.getInt("size");latest=saved.getInt("latest",-1);
            auto=saved.getBoolean("auto",true);scan.follow=saved.getBoolean("track",true);
            unaligned=saved.getByteArray("raw");adjusted=saved.getString("adjusted");
            accepted=saved.getBoolean("accepted");focus=saved.getInt("focus",-1);
            original=saved.getByteArray("original");previousFace=saved.getByteArray("prev");
        }
        stack=new FrameLayout(this);stack.setFitsSystemWindows(true);stack.setBackgroundColor(BG);
        setContentView(stack);
        LinearLayout root=editor=box(false);
        stack.addView(editor,new FrameLayout.LayoutParams(-1,-1));
        boolean wide=getResources().getConfiguration().orientation==2;
        boolean compact=getResources().getConfiguration().screenHeightDp<640;
        LinearLayout hdr=add(root,box(true),-1,46,0,0);
        hdr.setPadding(dp(12),0,dp(12),0);
        add(hdr,action("返回",13,this::finish),46,33,0,0);
        title=add(hdr,label("",18,WHITE,true),0,-1,1,9);
        load=add(hdr,action("载入当前",12,()->{
            if(original!=null){state=original;original=null;refresh();say("已撤销模拟修正");}
            else if(unaligned!=null){state=unaligned;modified();accepted=true;refresh();say("已恢复收录时的图案");}
            else confirmReplace("载入主界面的六面颜色？",()->{modified();state=source.clone();previousFace=null;latest=-1;refresh();});
        }),66,33,0,4);
        clear=add(hdr,action("清空",12,()->confirmReplace("清除已录入的六面？",()->{blank();refresh();})),43,33,0,4);
        add(hdr,action("?",15,this::help),32,33,0,4);
        LinearLayout body=add(root,box(wide),-1,0,1,0);
        LinearLayout top=add(body,box(false),wide?0:-1,wide?-1:0,1,0);
        top.setPadding(dp(11),0,dp(11),0);
        int screen=getResources().getConfiguration().screenHeightDp;
        int cubeHeight=wide?Math.max(92,Math.min(164,screen-270)):Math.max(98,Math.min(186,Math.round(screen*.195f)));
        LinearLayout side=wide?add(body,box(false),0,-1,1,0):null;
        if(wide)side.setPadding(0,0,dp(10),0);
        summary=add(wide?side:top,box(true),-1,cubeHeight,0,0);
        summary.setPadding(dp(9),dp(2),dp(9),dp(2));
        summary.setBackground(shape(PANEL,18));
        LinearLayout left=add(summary,box(false),0,-2,1,0);
        centered(left,"已收录",12,MUTED,false,21);
        progress=centered(left,"0 / 6",20,WHITE,true,31);
        progressLabel=centered(left,"0 / 54 格",12,MUTED,false,23);
        model=add(summary,new LiveCube(this),0,-1,1.76f,0);
        LinearLayout right=add(summary,box(false),0,-2,1,0);
        modeText=centered(right,"准备扫描",12,MUTED,false,21);
        viewed=centered(right,"",17,WHITE,true,31);
        followingHint=centered(right,"",12,MINT,false,23);
        model.setOnClickListener(v->{
            if(video){if(pose.face>=0)face=pose.face;edit();}
            else {frameMode.performClick();}
        });
        metrics=add(top,new MetricsBar(this,model),-1,22,0,3);
        film=add(top,box(true),-1,wide?32:40,0,4);
        LinearLayout bar=manualBar=add(top,box(true),-1,35,0,0);
        for(int k=0;k<6;k++){
            final int f=Scan.ORDER[k];
            tabs[f]=item(bar,Puzzle.LABEL[f],13,()->{face=f;focus=-1;resetScan();refresh();},k==0?0:4);
            MiniFace ch=chips[f]=add(film,new MiniFace(f),0,-1,1,k==0?0:4);
            ch.setOnClickListener(v->{
                face=f;focus=-1;
                if(scan.filled(state,f))edit();
                else{pose.clear();resetScan();refresh();}
            });
        }
        orientation=add(top,label("",14,WHITE,true),-1,33,0,0);orientation.setGravity(Gravity.CENTER);
        board=add(top,new Board(),-1,0,1,0);
        info=add(top,label("",13,MUTED,false),-1,32,0,0);info.setGravity(Gravity.CENTER);
        lower=add(wide?side:body,box(false),-1,wide?0:(compact?162:185),wide?1:0,0);
        lower.setPadding(dp(wide?0:11),dp(wide?6:0),dp(wide?0:11),dp(8));
        LinearLayout controls=add(lower,box(true),-1,0,1,0);
        shoot=item(controls,"用相机",14,()->{if(video){
            if(latest>=0&&!scan.filled(state,face))face=latest;
            edit();
        }else{
            if(n==2&&focus<0&&scan.filled(state,face)&&doneCount()<6)face=scan.next(state,face);
            video=true;useCamera();
        }},0);
        flip=item(controls,"转 90°",14,()->{if(video){front=!front;startCamera();}else rotating();},5);
        fill=item(controls,"整面填色",14,()->{
            if(video){
                if(scan.follow)scan.follow=false;
                else if(size==2){scan.follow=true;size=0;}else size++;
                cx=cy=.5f;resetScan();refresh();
            }
            else {for(int i=0;i<n*n;i++)paintCell(i);refresh();}
        },5);
        colors=add(lower,box(true),-1,0,1.1f,7);
        for(int i=0;i<6;i++){
            int k=i;
            palette[k]=item(colors,Puzzle.COLORS[k],12,()->{chosen=k;refresh();},k==0?0:4);
        }
        cameraBar=add(lower,box(true),-1,0,1.18f,7);
        autoButton=item(cameraBar,"自动连扫",13,()->{auto=!auto;resetScan();refresh();},0);
        save=add(cameraBar,action("收录本面",16,()->capture(false)),0,-1,1.55f,6);
        selected(save,true);
        read=add(lower,label("",13,MUTED,false),-1,32,0,0);read.setGravity(Gravity.CENTER);
        end=add(lower,box(true),-1,0,1,0);
        frameMode=item(end,"下一面",13,()->{
            int i=0;while(Scan.ORDER[i]!=face)i++;
            face=Scan.ORDER[(i+1)%6];focus=-1;pose.clear();resetScan();refresh();
        },0);
        item(end,"检查八角",13,this::doctor,5);
        TextView done=solveButton=add(end,action("校验并求解",14,this::commit),0,-1,1.42f,5);
        selected(done,true);
        refresh();
        if(saved!=null&&saved.getByteArray("guide")!=null){
            beginGuide(saved);
        }
    }
    private TextView centered(LinearLayout p,String label,int sp,int ink,boolean bold,int h){
        TextView t=add(p,label(label,sp,ink,bold),-1,h,0,0);t.setGravity(Gravity.CENTER);return t;
    }
    private void confirmReplace(String question,Runnable what){
        boolean empty=true;
        for(int f=0;f<6;f++)if(!scan.untouched(state,f))empty=false;
        if(empty){what.run();return;}
        new AlertDialog.Builder(this).setTitle(question).setMessage("此操作会替换当前录入的颜色。")
            .setNegativeButton("取消",null).setPositiveButton("确定",(d,i)->what.run()).show();
    }
    private void blank(){
        Arrays.fill(state,(byte)-1);
        if(n==3)for(int i=0;i<6;i++)state[i*9+4]=(byte)i;
        modified();previousFace=null;latest=-1;face=2;savedAt=0;pose.clear();
    }
    private void help(){
        dialog=true;
        new AlertDialog.Builder(this).setTitle("看着小魔方翻面")
            .setMessage("让一个面大致朝向镜头。灰格还没读到，金边代表正在预览，绿边代表该面已收录。点小魔方或已录的缩略图可以核对。\n\n三阶按中心色分面。自动找框连扫时，可保持这一面朝前，挪动手指露出问号处。绿圈代表刚才已看清的格子，九格读齐会自动收录。二阶没有中心，请按前、右、后、左、上、下顺序翻整颗。采集时不要拧层。\n\n连扫默认开。纯色面也能自动收录。让整面入框，停稳约一秒。三阶会检查色块交界处的缝隙，最后一面还会核对前五面的颜色数量。固定框下的纯色面、重复图案、三阶仅一格不同或边界不清时请点按收录。自动框不合适时可点「自动找框」切换固定框，拖动可以平移。\n\n收齐后会尝试拼合各面的朝向。后置连扫通过校验后会自动进入实景跟练。若有多种拼法，稍微倾斜，露出一条邻面，或点「实景跟练」核对。点「检查八角」可看立体提示。程序只在本机内存处理预览。")
            .setPositiveButton("明白",null).setOnDismissListener(d->{dialog=false;resetScan();}).show();
    }
    private void modified(){inReview=false;original=unaligned=null;accepted=false;adjusted=null;pending=null;focus=-1;}
    private void paintCell(int i){if(!(n==3&&i==4)){modified();state[face*n*n+i]=(byte)chosen;}}
    private void rotating(){
        byte[] copy=state.clone();int a=n*n*face;
        for(int k=0;k<n*n;k++)state[a+k%n*n+n-1-k/n]=copy[a+k];
        modified();refresh();
    }
    private int doneCount(){int total=0;for(int i=0;i<6;i++)if(scan.filled(state,i))total++;return total;}
    private String name(int f){return (n==3?Puzzle.COLORS[f]+"心":"")+Puzzle.LABEL[f]+"面";}
    private String axes(int f){
        return name(f)+"   ↑ "+(n==3?Puzzle.COLORS[ABOVE[f]]+"心":Puzzle.LABEL[ABOVE[f]]+"面")+"朝上   → "+
            (n==3?Puzzle.COLORS[RIGHT[f]]+"心":Puzzle.LABEL[RIGHT[f]]+"面")+"朝右";
    }
    private int active=-1;
    private void indicate(int f){
        if(active==f)return;
        active=f;orientation.setText(axes(f));for(MiniFace c:chips)c.invalidate();
        for(int i=0;i<6;i++)selected(tabs[i],f==i);
    }
    private void refresh(){
        if(board==null)return;
        int[] counts=new int[6];int filled=0;
        for(byte s:state)if(s>=0){counts[s]++;filled++;}
        for(int f=0;f<6;f++)tabs[f].setText(Puzzle.LABEL[f]+(scan.filled(state,f)?" ✓":""));
        active=-1;indicate(face);
        title.setText(video?"相机录入":"六面录入");
        summary.setVisibility(View.VISIBLE);
        metrics.setVisibility(video?View.VISIBLE:View.GONE);
        film.setVisibility(video?View.VISIBLE:View.GONE);
        manualBar.setVisibility(video?View.GONE:View.VISIBLE);
        orientation.setVisibility(video?View.GONE:View.VISIBLE);
        solveButton.setText(video&&!front?"实景跟练":"校验并求解");
        boolean compactCamera=video&&n==3;
        read.setVisibility(compactCamera?View.GONE:View.VISIBLE);
        LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)end.getLayoutParams();
        lp.topMargin=dp(compactCamera?7:0);end.setLayoutParams(lp);
        if(getResources().getConfiguration().orientation!=2){
            boolean compact=getResources().getConfiguration().screenHeightDp<640;
            LinearLayout.LayoutParams hp=(LinearLayout.LayoutParams)lower.getLayoutParams();
            hp.height=dp(compactCamera?(compact?143:161):(compact?162:185));lower.setLayoutParams(hp);
        }
        frameMode.setText("下一面");
        frameMode.setVisibility(video&&n==3?View.GONE:View.VISIBLE);
        progress.setText(doneCount()+" / 6");
        int scanned=filled;
        if(n==3)for(int f=0;f<6;f++)if(scan.untouched(state,f))scanned--;
        progressLabel.setText(scanned+" / "+state.length+" 格");
        int visible=video&&pose.face>=0?pose.face:face;
        showModel(visible,null,video&&pose.face>=0?pose.turns:0,0);
        for(MiniFace ch:chips)ch.invalidate();
        load.setVisibility(video?View.GONE:View.VISIBLE);clear.setVisibility(video?View.GONE:View.VISIBLE);
        load.setText(original!=null?"撤销修正":unaligned!=null?"撤销拼合":"载入当前");
        cameraBar.setVisibility(video?View.VISIBLE:View.GONE);colors.setVisibility(video?View.GONE:View.VISIBLE);
        for(int f=0;f<6;f++){
            palette[f].setText((chosen==f?"✓ ":"")+Puzzle.COLORS[f]+counts[f]);
            style(palette[f],Puzzle.INK[f],DARK);
            palette[f].setAlpha(chosen==f?1f:.78f);
        }
        shoot.setText(video?"核对填色":"用相机");flip.setText(video?(front?"换后置":"换前置"):"转 90°");
        fill.setText(video?(scan.follow?"自动找框":"框 "+Math.round(100*SIZES[size])+"%"):"整面填色");
        autoButton.setText(auto?"连扫 · 开":"连扫 · 关");selected(autoButton,auto);
        getWindow().setFlags(video?WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON:0,WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        info.setTextColor(MUTED);read.setTextColor(original!=null?GOLD:MUTED);
        if(video){
            info.setText(error!=null?error:"让色块中心对准圆点，可拖动取景框");
            read.setText("下一面建议拍 "+name(face)+" · 只翻整颗，别拧层");
            save.setText(error==null?"等待画面":"重试镜头");enabled(save,error!=null);
        }else{
            info.setText(focus>=0?"请核对圈出的格子 · 选色后点格子修改":adjusted!=null?adjusted:"选颜色再点格子，点模型换面");
            read.setText(original!=null?"模拟修正中 · 核对实物后再按解法操作":"已填 "+filled+" / "+state.length+" 格    每色应有 "+n*n+" 格");
        }
        board.invalidate();
    }
    private void edit(){video=false;stop();pose.clear();refresh();}
    private void showModel(int f,byte[] preview,int turns,float roll){
        showModel(f,preview,turns,roll,-1,0);
    }
    private void showModel(int f,byte[] preview,int turns,float roll,int edge,float tilt){
        boolean stored=scan.filled(state,f);
        if(video&&preview!=null)model.track(n,state,4*f+turns,roll,edge,tilt,preview,stored);
        else model.scan(n,state,f,preview,turns,stored,roll);
        describeFace(f,preview,stored);
    }
    private void describeFace(int f,byte[] preview,boolean stored){
        text(viewed,n==3?Puzzle.COLORS[f]+"色中心":Puzzle.LABEL[f]+"面");
        viewed.setTextColor(n==3?Puzzle.INK[f]:WHITE);
        text(modeText,stored?"已收录":preview==null?"待收录":"正在预览");
        modeText.setTextColor(stored?MINT:preview!=null?GOLD:MUTED);
        text(followingHint,!video?"点模型换面":doneCount()==6?"六面收齐":stored?"翻到下一面":"正对镜头");
    }
    private void applyOrientation(byte[] candidate){
        byte[] old=state;
        accepted=true;pending=null;
        if(Arrays.equals(old,candidate))return;
        int changed=0;
        for(int f=0;f<6;f++)if(FaceAlignment.turns(n,old,candidate,f)!=0)changed++;
        if(pose.face>=0)pose.turns=(pose.turns-FaceAlignment.turns(n,old,candidate,pose.face)+4)%4;
        unaligned=old;state=candidate.clone();
        adjusted="已对齐 "+changed+" 个面的方向，颜色未改";
    }
    private void align(){
        if(accepted||pending!=null||doneCount()!=6||original!=null)return;
        int err=Puzzle.check(n,state);
        // A camera scan can have several legal orientations even if its first
        // interpretation passes the validator. Manual input uses explicit axes.
        if((err>0&&err<4)||(err==0&&latest<0)){accepted=true;return;}
        FaceAlignment result=FaceAlignment.find(n,state);
        int count=result.legal.size()+result.twisted.size();
        if(count==1)applyOrientation((result.legal.isEmpty()?result.twisted:result.legal).get(0));
        else if(count>1)pending=result;
        else accepted=true;
    }
    private void inspect(boolean solve){
        if(video)edit();
        align();refresh();
        if(pending!=null){
            new OrientationChoice(this,n,state,pending,choice->{
                applyOrientation(choice);refresh();inspect(solve);
            });
            return;
        }
        int err=Puzzle.check(n,state);
        if(!solve||err==4||err==5){
            CornerDoctor.show(this,n,state,corrected->{
                original=state.clone();adjusted=null;
                for(int i=0;i<state.length;i++)if(state[i]!=corrected[i]){face=i/(n*n);break;}
                state=corrected;focus=-1;refresh();
            },(f,p)->{face=f;focus=p;refresh();});return;
        }
        if(err!=0){
            if(err==1)for(int f:Scan.ORDER)if(!scan.filled(state,f)){face=f;break;}
            refresh();say(Puzzle.error(err));return;
        }
        if(original!=null){
            new AlertDialog.Builder(this).setTitle("试算模拟修正后的局面？")
                .setMessage("先查看解法。实物颜色应与模型一致，才可跟着操作。")
                .setNegativeButton("再核对",null).setPositiveButton("试算解法",(d,i)->submit()).show();
        }else submit();
    }
    private void doctor(){requestGuide=false;inspect(false);}
    private void commit(){
        requestGuide=video&&!front;
        if(requestGuide&&error!=null){useCamera();return;}
        if(requestGuide){
            align();
            if(pending==null&&original==null&&Puzzle.check(n,state)==0){beginGuide(null);return;}
        }
        inspect(true);
    }
    private void submit(){
        if(requestGuide&&original==null&&checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED){
            beginGuide(null);
            if(feed==null)startCamera();
        }else sendToPlayer(state);
    }
    private void sendToPlayer(byte[] cube){
        setResult(RESULT_OK,new Intent().putExtra("cube",cube));finish();
    }
    private void beginGuide(Bundle restored){
        if(guide!=null||isFinishing()||isDestroyed())return;
        front=false;video=true;requestGuide=false;inReview=false;
        int first=pose.face<0?face*4:pose.face*4+pose.turns;
        guide=new Practice(this,n,restored!=null?restored.getByteArray("guide"):state,first,restored);
        guide.watch();
        stack.addView(guide,new FrameLayout.LayoutParams(-1,-1));
        editor.setVisibility(View.GONE);board.image=null;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    void endGuide(byte[] updated,boolean play){
        if(guide==null)return;
        int[] route=guide.remainingPath();
        guide.release();stack.removeView(guide);guide=null;
        if(play){
            setResult(RESULT_OK,new Intent().putExtra("cube",updated).putExtra("route",route));
            finish();return;
        }
        editor.setVisibility(View.VISIBLE);
        if(!Arrays.equals(state,updated)){
            state=updated.clone();modified();accepted=true;latest=-1;previousFace=null;
        }
        inReview=true;pose.clear();resetScan();refresh();
    }
    @Override public void onBackPressed(){
        if(guide!=null)guide.leave();else super.onBackPressed();
    }
    private void useCamera(){
        video=true;refresh();
        if(checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)startCamera();
        else if(!requesting){requesting=true;requestPermissions(new String[]{Manifest.permission.CAMERA},1);}
    }
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){
        super.onRequestPermissionsResult(r,p,g);
        if(r!=1)return;
        requesting=false;
        if(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED){if(video&&live)startCamera();}
        else {edit();say("没有开启相机，仍可手动填色。");}
    }
    private void startCamera(){
        stop();video=true;refresh();
        if(!live)return;
        feed=new Feed(this,false,front,n,getWindowManager().getDefaultDisplay().getRotation()*90,this);
        if(guide!=null)guide.watch();
        feed.start();
    }
    private void resetScan(){pairChoice=null;pairCount=0;lastUp=-1;upStreak=0;scan.reset();solidCapture.reset();fusion.reset();if(save!=null&&video)enabled(save,false);if(board!=null)board.invalidate();}
    private void stop(){
        if(feed!=null){feed.close();feed=null;}
        metrics.reset();livePose.reset();error=null;drag=false;resetScan();board.image=null;
        if(guide!=null)guide.pause();
    }
    private boolean displayFrame(long now,Flank side,int g,byte[] a,boolean exact){
        int edge=side==null?scan.edge:side.edge;
        // Never reinterpret a rejected square as a newly oriented face.
        // Only propagate prior motion until fresh geometry is available.
        boolean rejected=n==3&&scan.follow&&scan.located&&side==null&&g<0&&!fusion.verifiedGrid;
        boolean seen=rejected?livePose.coast(scan.optics,-1,0,-1,0,now):
            livePose.update(scan.optics,g,side==null?scan.roll:side.roll,
                edge,side==null?scan.tilt:side.tilt,exact,now);
        metrics.pose(livePose);
        if(seen){
            boolean direct=g>=0&&livePose.grip==g&&
                (livePose.source==VisualPose.GRID||livePose.source==VisualPose.PAIR);
            int f=livePose.grip/4;
            boolean stored=scan.filled(state,f);
            model.followPose(n,state,livePose,direct?a:null,stored);
            if(direct)describeFace(f,a,stored);
            if(edge>=0&&direct)text(followingHint,"双面预览");
        }
        return seen;
    }
    @Override public boolean useTracker(){return false;}
    @Override public void frame(int[] pixels,int w,int h,int[] r,int fps){
        measured(pixels,w,h,r,fps,null,-1);
    }
    @Override public void measured(int[] pixels,int w,int h,int[] r,int fps,Scan prepared,int sensor){
        if(!video||!live||dialog||error!=null)return;
        if(guide!=null){guide.frame(pixels,w,h,prepared,sensor);return;}
        if(board.image==null||board.image.getWidth()!=w||board.image.getHeight()!=h)
            board.image=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        board.image.setPixels(pixels,0,w,0,0,w,h);
        long t=SystemClock.elapsedRealtime();
        scan.push(pixels,w,h,cx,cy,SIZES[size],t,prepared);
        // Adjacent centers provide an early visual pose. The recording gate
        // below remains independent, so a tilted preview never stores a face.
        Flank side=scan.follow&&n==3&&scan.edge<0?scan.wide(pixels):null;
        int e=side==null?scan.edge:side.edge;
        byte[] a=side==null?scan.cells:side.front,b=side==null?scan.neighbor:side.cells;
        int g=e<0?-1:Witness.pose(a[4],b[4],e);
        if(scan.oblique){
            boolean seen=displayFrame(t,side,g,a,g>=0);
            metrics.sample(sensor,scan,side,seen,"核对",pairCount);
            // An oblique sample is for verification only. Do not project a
            // square guide on it, or mix it with square capture evidence.
            solidCapture.reset();fusion.reset();upStreak=0;
            boolean checking=pending!=null&&auto&&!front&&!inReview&&scan.edge>=0;
            byte[] choice=checking&&scan.stable?Sight.distinguish(pending,scan.cells,scan.neighbor,scan.edge):null;
            if(choice!=pairChoice){pairChoice=choice;pairCount=0;}
            if(choice!=null&&++pairCount>=4){
                applyOrientation(choice);refresh();pairChoice=null;pairCount=0;
                if(Puzzle.check(n,state)==0){beginGuide(null);return;}
            }
            enabled(save,false);board.invalidate();
            text(info,checking?"正在核对两个面的朝向":"稍转整颗，让其中一面完整朝向镜头");
            info.setTextColor(GOLD);return;
        }
        pairChoice=null;pairCount=0;
        int f=pose.observed(scan,state,face);
        boolean duplicate=n==2&&f!=face;
        boolean known=scan.filled(state,f);
        boolean good=scan.stable&&!drag;
        boolean extra=auto&&solidCapture.push(scan,pixels,state,f,previousFace,t);
        // Keep every observation in the same position on the same face.
        // An oblique pair, manual adjustment or explicit re-entry ends it.
        boolean fused=false;
        boolean validate=n==3&&scan.follow&&side==null;
        if(validate)fused=fusion.push(scan,pixels,state,previousFace,t,auto&&!drag&&!known);
        else fusion.reset();
        boolean smart=(extra||scan.mayAutoSave(state,f,previousFace))&&!duplicate&&fusion.rawSafe;
        boolean possible=scan.fits(state,f);
        boolean recent=t-savedAt<950&&lastMessage!=null;
        boolean complete=doneCount()==6;
        boolean reliable=!validate||fusion.verifiedGrid||scan.solidGrid||solidCapture.watching()
            ||(scan.solid&&scan.located&&scan.evidence>=80)
            ||(!scan.located&&scan.ready);
        boolean found=reliable&&pose.update(scan,state,f);
        boolean assembling=fusion.showing&&fusion.face==f;
        if(assembling)a=fusion.preview;
        boolean recognized=fusion.seenTurn>=0;
        if((found||assembling||recognized)&&g<0)indicate(f);
        int turn=recognized?fusion.seenTurn:pose.face==f?pose.turns:ScanPose.predict(pose.face,pose.turns,f);
        int grip=g>=0?g:(found||assembling||recognized?4*f+turn:-1);
        boolean tracked=displayFrame(t,side,grip,a,g>=0||recognized||found&&pose.matching);
        metrics.sample(sensor,scan,side,tracked,scan.stable?"稳定":found?"跟踪":"读色",0);
        String status;
        boolean warn=false;
        if(complete){
            int err=Puzzle.check(n,state);
            if(pending!=null&&n==3&&!front&&auto&&good&&!inReview){
                int up=SideHint.above(scan,pixels);
                if(up!=lastUp){lastUp=up;upStreak=0;}
                if(up>=0&&++upStreak>=5){
                    byte[] choice=Grip.distinguish(pending,scan.cells,up);
                    if(choice!=null){
                        applyOrientation(choice);refresh();
                        err=Puzzle.check(n,state);
                        if(err==0){beginGuide(null);return;}
                    }
                }
            }else upStreak=0;
            if(pending!=null)status=n==3&&!front&&auto?
                "略倾露出邻面，或点「实景跟练」核对":"有多种拼法 · 点右下角核对朝向";
            else if(err==5)status="可能有扭角 · 点「检查八角」看立体提示";
            else if(err!=0)status="颜色或朝向有冲突 · 请检查八角";
            else if(known&&good&&!pose.matching)status="和已录图案不一致 · 请核对";
            else status=adjusted!=null?adjusted+" · 可求解":"六面齐全 · 校验通过，可以求解";
            warn=err!=0||pending!=null;
        }
        else if(assembling&&fusion.overflow){status="有颜色超出数量 · 请核对已录的面";warn=true;}
        else if(assembling&&fusion.partial){
            if(fusion.verified==9)status="本面已读齐 · 保持片刻";
            else if(fusion.verified>0)status="已读 "+fusion.verified+" / 9 格 · 露出问号处，稍停";
            else status="正在逐格读色 · 保持这面朝前";
        }
        else if(recent)status=lastMessage;
        else if(recognized)status="已收录 · 翻到任意未录的中心色";
        else if(!fusion.rawSafe&&!known&&scan.untouched(state,f))status="露出中心和边缘 · 手指可换位置";
        else if(scan.seen==0)status="移近魔方，露出完整的一面";
        else if(scan.seen<n*n||scan.quality<n*n)status="读清 "+scan.quality+" / "+n*n+" 格 · 稍停并避开反光";
        else if(found&&known&&pose.matching)status=n==3?"已收录 · 翻到任意未录的中心色":"已收录 · 请翻到"+name(face);
        else if(!good)status="正在读色 · 让这一面停稳";
        else if(known&&!pose.matching){status="和已存图案不同 · 请核对朝向和颜色";warn=true;}
        else if(known)status=n==3?"已收录 · 翻到任意未录的中心色":"已收录 · 请翻到"+name(face);
        else if(!possible){status="有颜色超出数量 · 点按后核对";warn=true;}
        else if(auto&&!scan.untouched(state,f))status="已有手动填色 · 点按确认替换";
        else if(scan.solid){
            if(!auto||!scan.follow)status="整面同色 · 点「收录"+name(f)+"」";
            else if(solidCapture.finishing)status="与前五面颜色数量吻合 · 稍停自动收录";
            else if(scan.solidGrid||solidCapture.watching())status="已找到纯色面 · 保持一秒自动收录";
            else {status=scan.elapsed<1600?"让整个纯色面入框，停稳一秒":"看不清格缝 · 稍微拉远或点按收录";warn=true;}
        }
        else if(scan.nearSolid)status="仅一格不同 · 请核对后点按收录";
        else if(!scan.aligned||scan.weakGrid)status="边界不明显 · 对准后点按收录";
        else if(auto&&scan.follow&&!scan.located&&!smart)status="用固定框读色 · 保持对准或点按收录";
        else if(auto)status="已稳定 · 即将收录";
        else status="已读清 "+scan.seen+" 格 · 核对后收录";
        text(info,status);info.setTextColor(!warn&&(recent||complete||good&&possible&&(scan.aligned||solidCapture.watching()))?MINT:GOLD);
        text(read,n==2?axes(face):"");
        enabled(save,true);
        text(save,scan.seen==0?"定格核对":duplicate?"仍录为"+Puzzle.LABEL[face]+"面":known?"重录"+name(f):
            (assembling?fusion.verified<n*n:scan.seen<n*n)?"定格补色":"收录"+name(f));
        board.invalidate();
        if(fused&&assembling&&t-savedAt>700){
            // Only verified observations enter state automatically.
            storeFace(f,ScanPose.canonical(3,fusion.preview,turn),false);
        }else if(auto&&good&&smart&&found&&t-savedAt>700)capture(true);
    }
    private void text(TextView v,String s){if(!s.contentEquals(v.getText()))v.setText(s);}
    @Override public void error(String message){
        error=message;resetScan();refresh();
        if(guide!=null)guide.error(message);
    }
    private void capture(boolean automatic){
        if(error!=null){useCamera();return;}
        if(!video||board.image==null||dialog||drag)return;
        int f=scan.target(face);
        int turn=n==3&&pose.face==f?pose.turns:0;
        // Freeze the visible overlay, including any genuine unknowns. If
        // previously observed colors differ from the raw frame, require
        // review so tapping never silently saves a finger as a sticker.
        boolean assembling=!automatic&&fusion.showing&&fusion.partial&&fusion.face==f;
        byte[] snapshot=ScanPose.canonical(n,assembling?fusion.preview:scan.cells,turn);
        boolean duplicate=n==2&&pose.observed(scan,state,face)!=face;
        boolean incomplete=assembling?fusion.verified<n*n:scan.seen<n*n;
        boolean check=assembling||incomplete||scan.quality!=n*n||!scan.fits(state,f);
        if(!scan.untouched(state,f)||check||duplicate||Arrays.equals(snapshot,previousFace)){
            if(automatic)return;
            dialog=true;
            String msg=(!scan.untouched(state,f)?"会替换这一面的旧记录。\n":"")+
                (incomplete?"请核对可见颜色，并手动补上空格。":
                 (assembling?fusion.overflow:!scan.fits(state,f))?"有颜色超出应有数量，请检查已录入的面。":
                 duplicate||Arrays.equals(snapshot,previousFace)?"与已录图案相同，请确认已翻面。":"请确认每格颜色和朝向。");
            new AlertDialog.Builder(this).setTitle("录入"+name(f)+"？").setMessage(msg)
                .setNegativeButton("重拍",null).setPositiveButton("录入并核对",(d,i)->storeFace(f,snapshot,true))
                .setOnDismissListener(d->{dialog=false;resetScan();}).show();
        }else storeFace(f,snapshot,check);
    }
    private void storeFace(int f,byte[] snapshot,boolean review){
        modified();
        for(int i=0;i<n*n;i++)if(!(n==3&&i==4))state[f*n*n+i]=snapshot[i];
        previousFace=snapshot;latest=face=f;
        savedAt=SystemClock.elapsedRealtime();
        board.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        if(review){edit();say("核对"+name(f)+"，可点格子修正");return;}
        if(doneCount()==6){
            align();resetScan();refresh();
            lastMessage="六面已收齐";info.setText(adjusted!=null?adjusted:lastMessage);
            if(auto&&!front&&pending==null&&Puzzle.check(n,state)==0)beginGuide(null);
            return;
        }
        face=scan.next(state,f);
        lastMessage="已录 "+name(f)+(n==3?"  ·  翻到下一面":"  ·  下一面拍 "+name(face));
        resetScan();refresh();info.setText(lastMessage);
    }
    @Override protected void onDestroy(){if(guide!=null)guide.release();if(model!=null)model.release();super.onDestroy();}
    @Override protected void onResume(){super.onResume();live=true;if(video&&feed==null&&!requesting)useCamera();}
    @Override protected void onPause(){live=false;stop();super.onPause();}
    @Override protected void onSaveInstanceState(Bundle b){
        if(guide!=null)guide.save(b);
        super.onSaveInstanceState(b);b.putInt("face",face);b.putInt("color",chosen);b.putByteArray("state",state);
        b.putBoolean("auto",auto);b.putBoolean("track",scan.follow);b.putByteArray("raw",unaligned);
        b.putString("adjusted",adjusted);b.putBoolean("accepted",accepted);b.putInt("focus",focus);
        b.putBoolean("front",front);b.putBoolean("video",video);b.putInt("size",size);b.putInt("latest",latest);
        b.putByteArray("original",original);b.putByteArray("prev",previousFace);
    }
    /** Always show all six captured grids, including the back of the model. */
    private final class MiniFace extends View{
        final int f;
        final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
        MiniFace(int f){
            super(InputActivity.this);this.f=f;setClickable(true);setContentDescription(name(f));
        }
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight();
            float side=Math.min(w-dp(16),h-dp(10)),u=side/n,ox=(w-side-dp(10))*.5f,oy=(h-side)*.5f;
            boolean ok=scan.filled(state,f);
            ink.setStyle(Paint.Style.FILL);
            ink.setColor(ok?ACTIVE:PANEL);c.drawRoundRect(1,1,w-1,h-1,dp(9),dp(9),ink);
            for(int i=0;i<n*n;i++){
                int v=state[f*n*n+i];
                float px=ox+(i%n)*u,py=oy+(i/n)*u;
                ink.setColor(v<0?0xff3b4c64:Puzzle.INK[v]);
                c.drawRoundRect(px+.65f,py+.65f,px+u-.65f,py+u-.65f,dp(1.5f),dp(1.5f),ink);
            }
            ink.setColor(ok?MINT:MUTED);ink.setTextSize(dp(10));ink.setTextAlign(Paint.Align.CENTER);
            c.drawText(ok?"✓":n==3?Puzzle.COLORS[f]:Puzzle.LABEL[f],ox+side+dp(6),h*.5f+dp(3.5f),ink);
            if(active==f){
                ink.setColor(ok?MINT:GOLD);ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(dp(1.5f));
                c.drawRoundRect(1,1,w-1,h-1,dp(9),dp(9),ink);
            }
        }
    }
    private final class Board extends View{
        final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        Bitmap image;
        final RectF bounds=new RectF(),frame=new RectF();
        float startX,startY,oldX,oldY;
        Board(){super(InputActivity.this);setBackground(shape(PANEL,16));}
        private void labelAt(Canvas c,String s,float x,float y,int color,float size){
            pen.setStyle(Paint.Style.FILL);pen.setColor(color);pen.setTextAlign(Paint.Align.CENTER);
            pen.setTextSize(size);c.drawText(s,x,y-(pen.descent()+pen.ascent())*.5f,pen);
        }
        @Override protected void onDraw(Canvas c){
            int w=getWidth(),h=getHeight();
            if(video){
                if(image==null){
                    labelAt(c,error==null?"正在打开相机…":"镜头暂不可用",w*.5f,h*.5f,MUTED,dp(15));return;
                }
                float sx=(float)w/image.getWidth(),sy=(float)h/image.getHeight();
                float s=Math.min(sx,sy);
                // Enlarge the camera view without clipping a single sample or
                // corner of the rotated guide. Manual dragging uses the whole frame.
                if(scan.follow&&scan.side>0){
                    float half=scan.side*.5f;
                    float radius=half*(float)(Math.abs(Math.sin(scan.roll))+Math.abs(Math.cos(scan.roll)))+4;
                    float ex=Math.abs(scan.x+half-image.getWidth()*.5f)+radius;
                    float ey=Math.abs(scan.y+half-image.getHeight()*.5f)+radius;
                    float limit=Math.min(Math.max(sx,sy),Math.min(w/(2*ex),h/(2*ey)));
                    s=Math.max(s,Math.min(s*1.28f,limit));
                }
                float x=(w-image.getWidth()*s)*.5f,y=(h-image.getHeight()*s)*.5f;
                bounds.set(x,y,w-x,h-y);pen.setColor(WHITE);c.drawBitmap(image,null,bounds,pen);
                if(scan.side<=0||scan.oblique)return;
                frame.set(x+s*scan.x,y+s*scan.y,x+s*(scan.x+scan.side),y+s*(scan.y+scan.side));
                float l=frame.left,t=frame.top,b=frame.bottom,r=frame.right,u=frame.width()/n;
                c.save();
                float angle=(float)Math.toDegrees(scan.roll);
                c.clipRect(bounds);
                c.rotate(angle,frame.centerX(),frame.centerY());
                int base=c.save();
                c.clipOutRect(frame);c.drawColor(0x60081220);c.restoreToCount(base);
                pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(dp(1));
                pen.setColor(0x99ffffff);
                for(int i=1;i<n;i++){
                    c.drawLine(l+i*u,t,l+i*u,b,pen);c.drawLine(l,t+i*u,r,t+i*u,pen);
                }
                pen.setStrokeWidth(dp(2));pen.setColor(scan.stable?(scan.solid&&!scan.solidGrid&&!solidCapture.watching()?GOLD:MINT):WHITE);
                c.drawRoundRect(frame,dp(5),dp(5),pen);
                float radius=Math.min(dp(13),u*.235f);
                for(int i=0;i<n*n;i++){
                    int color=fusion.showing?fusion.preview[i]:scan.cells[i];
                    boolean retained=fusion.showing&&(fusion.remembered&(1<<i))!=0;
                    float a=l+(i%n+.5f)*u,d=t+(i/n+.5f)*u;
                    pen.setStyle(Paint.Style.FILL);pen.setColor(0xee0b1324);c.drawCircle(a,d,radius+dp(2),pen);
                    pen.setColor(color<0?SOFT:Puzzle.INK[color]);c.drawCircle(a,d,radius,pen);
                    String symbol=color<0?"?":Puzzle.COLORS[color];
                    c.save();c.rotate(-angle,a,d);
                    labelAt(c,symbol,a,d,color<0||color==5||color==1?WHITE:BG,radius*1.05f);
                    c.restore();
                    if(retained||color<0||scan.measurements[9+i]<72){
                        pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(dp(2));pen.setColor(retained?MINT:GOLD);
                        c.drawCircle(a,d,radius+dp(2),pen);
                    }
                }
                c.restore();
            }else{
                float side=Math.min(w,h)*.92f,u=side/n;
                frame.set((w-side)/2,(h-side)/2,(w+side)/2,(h+side)/2);
                pen.setStyle(Paint.Style.FILL);
                for(int i=0;i<n*n;i++){
                    float x=frame.left+(i%n)*u,y=frame.top+(i/n)*u;int col=state[face*n*n+i];
                    pen.setColor(col<0?0xff30455e:Puzzle.INK[col]);
                    c.drawRoundRect(x+dp(2),y+dp(2),x+u-dp(2),y+u-dp(2),u*.13f,u*.13f,pen);
                    if(col<0||(n==3&&i==4))
                        labelAt(c,col<0?"+":Puzzle.LABEL[face],x+u/2,y+u/2,col<0?MUTED:DARK,u*.24f);
                    if(focus==i){
                        pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(dp(5));pen.setColor(BG);
                        c.drawCircle(x+u/2,y+u/2,u*.32f,pen);
                        pen.setStrokeWidth(dp(2));pen.setColor(WHITE);
                        c.drawCircle(x+u/2,y+u/2,u*.32f,pen);
                        pen.setStyle(Paint.Style.FILL);
                    }
                    if(original!=null&&original[face*n*n+i]!=col)
                        labelAt(c,"↻",x+u/2,y+u/2,BG,u*.4f);
                }
            }
        }
        private float clamp(float v,float edge){return Math.min(1-edge,Math.max(edge,v));}
        @Override public boolean onTouchEvent(MotionEvent e){
            if(video){
                if(image==null||bounds.width()<=0)return false;
                if(e.getAction()==MotionEvent.ACTION_DOWN){
                    startX=e.getX();startY=e.getY();oldX=cx;oldY=cy;drag=true;
                    if(scan.follow&&scan.located){
                        oldX=(scan.x+scan.side*.5f)/image.getWidth();
                        oldY=(scan.y+scan.side*.5f)/image.getHeight();
                    }
                }else if(e.getAction()==MotionEvent.ACTION_MOVE&&drag){
                    if(scan.follow&&Math.hypot(e.getX()-startX,e.getY()-startY)>dp(5)){
                        scan.follow=false;fill.setText("框 "+Math.round(100*SIZES[size])+"%");
                    }
                    float radius=SIZES[size]*Math.min(bounds.width(),bounds.height())*.5f;
                    cx=clamp(oldX+(e.getX()-startX)/bounds.width(),radius/bounds.width());
                    cy=clamp(oldY+(e.getY()-startY)/bounds.height(),radius/bounds.height());
                }else if(e.getAction()==MotionEvent.ACTION_UP||e.getAction()==MotionEvent.ACTION_CANCEL){
                    drag=false;resetScan();performClick();
                }
                return true;
            }
            if(e.getAction()==MotionEvent.ACTION_UP&&frame.contains(e.getX(),e.getY())){
                int x=(int)((e.getX()-frame.left)/frame.width()*n),y=(int)((e.getY()-frame.top)/frame.height()*n);
                if(x>=0&&y>=0&&x<n&&y<n){paintCell(y*n+x);refresh();}
                performClick();
            }
            return true;
        }
        @Override public boolean performClick(){super.performClick();return true;}
    }
}
