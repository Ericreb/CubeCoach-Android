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
    private final TextView[] palette=new TextView[6];
    private TextView title,info,orientation,save,caption,aux,manualAux,manualSubmit,orderTwo,orderThree;
    private LinearLayout colors,cameraBar,manualActions,lower;
    private boolean fromAR,oldAuto;
    private int retaking=-1,previousTarget=2;
    private final int[] sequence=Scan.ORDER.clone();
    private Bundle otherOrder;
    private android.app.Dialog blocking;
    private Board board;
    private Scan scan;
    private final SolidCapture solidCapture=new SolidCapture();
    private final CaptureFusion fusion=new CaptureFusion();
    private LiveCube model;
    private MetricsBar metrics;
    private ScanPose pose;
    private final VisualPose livePose=new VisualPose();
    private TextView viewed,modeText,progress,followingHint,read;
    private final MiniFace[] chips=new MiniFace[6];
    private LinearLayout orderBar,film;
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
        n=saved!=null?saved.getInt("order",3):getIntent().getIntExtra("n",3);
        if(n!=2&&n!=3)n=3;
        fromAR=getIntent().getBooleanExtra("fromAR",getIntent().getBooleanExtra("camera",false));
        source=getIntent().getByteArrayExtra("cube");
        if(source==null||source.length!=6*n*n)source=Puzzle.clean(n);
        state=new byte[6*n*n];scan=new Scan(n);scan.follow=true;pose=new ScanPose(n);blank();
        video=getIntent().getBooleanExtra("camera",false);
        if(saved!=null){
            restoreDraft(saved);
            video=saved.getBoolean("video");otherOrder=saved.getBundle("other");
            retaking=saved.getInt("retaking",-1);oldAuto=saved.getBoolean("oldAuto",true);previousTarget=saved.getInt("previousTarget",2);
        }else if(!fromAR&&!video){
            state=source.clone();chosen=face;
        }
        stack=new FrameLayout(this);stack.setFitsSystemWindows(true);stack.setBackgroundColor(BG);
        setContentView(stack);
        LinearLayout root=editor=box(false);
        stack.addView(editor,new FrameLayout.LayoutParams(-1,-1));
        boolean wide=getResources().getConfiguration().orientation==2;
        int height=getResources().getConfiguration().screenHeightDp;
        boolean compact=height<650;
        int gap=compact?8:14,sidePad=wide?12:18;
        LinearLayout hdr=add(root,box(true),-1,compact?48:56,0,0);
        hdr.setPadding(dp(sidePad-6),0,dp(sidePad-6),0);
        add(hdr,iconButton("back","返回",this::onBackPressed),44,44,0,0);
        title=add(hdr,label("",18,WHITE,true),0,-1,1,0);title.setGravity(Gravity.CENTER);
        add(hdr,iconButton("more","更多操作",this::options),44,44,0,0);
        LinearLayout body=add(root,box(wide),-1,0,1,0);
        body.setPadding(dp(sidePad),dp(wide?0:4),dp(sidePad),dp(compact?10:20));
        LinearLayout top=add(body,box(false),wide?0:-1,wide?-1:0,1,0);
        LinearLayout side=wide?add(body,box(false),0,-1,1,12):top;
        LinearLayout overview=add(side,box(true),-1,compact?40:44,0,0);
        orderBar=add(overview,box(true),138,-1,0,0);
        orderBar.setBackground(shape(PANEL,14));orderBar.setPadding(dp(3),dp(3),dp(3),dp(3));
        orderTwo=item(orderBar,"二阶",14,()->switchOrder(2),0);
        orderThree=item(orderBar,"三阶",14,()->switchOrder(3),3);
        orientation=add(overview,label("",15,WHITE,true),0,-1,1,0);
        progress=add(overview,label("",16,MINT,true),0,-1,1,6);
        progress.setGravity(Gravity.CENTER_VERTICAL|Gravity.END);
        film=add(side,box(true),-1,compact?39:46,0,gap);
        // Keep the original preview/metrics sinks for measured() without giving
        // engineering diagnostics a row in the normal scan layout.
        model=new LiveCube(this);metrics=new MetricsBar(this,model);
        modeText=label("",12,MUTED,false);viewed=label("",12,MUTED,false);followingHint=label("",12,MUTED,false);read=label("",12,MUTED,false);
        for(int k=0;k<6;k++){
            final int f=k;
            MiniFace ch=chips[k]=add(film,new MiniFace(f),0,-1,1,k==0?0:5);
            ch.setOnClickListener(v->{
                int target=video?sequence[f]:Scan.ORDER[f];
                if(video){if(scan.filled(state,target))review(target);}
                else selectManual(target);
            });
        }
        if(wide)add(side,new View(this),-1,0,1,0);
        FrameLayout preview=add(top,new FrameLayout(this),-1,0,1,wide?0:gap);
        preview.setBackground(shape(PANEL,20));preview.setClipToOutline(true);
        board=new Board();preview.addView(board,new FrameLayout.LayoutParams(-1,-1));
        caption=label("",12,WHITE,false);
        caption.setBackground(shape(0xb30b1220,12));caption.setPadding(dp(10),0,dp(10),0);
        FrameLayout.LayoutParams tag=new FrameLayout.LayoutParams(-2,dp(26),Gravity.TOP|Gravity.START);
        tag.leftMargin=dp(9);tag.topMargin=dp(9);preview.addView(caption,tag);
        info=add(side,label("",14,WHITE,true),-1,compact?32:40,0,wide?3:4);
        info.setGravity(Gravity.CENTER);
        lower=add(wide?side:body,box(false),-1,-2,0,wide?0:4);
        colors=add(lower,box(true),-1,compact?40:50,0,0);
        for(int i=0;i<6;i++){
            int k=i;
            palette[k]=item(colors,Puzzle.COLORS[k],14,()->{chosen=k;refresh();},k==0?0:6);
        }
        int h=compact?46:54;
        cameraBar=add(lower,box(true),-1,h,0,0);
        aux=add(cameraBar,action("手动填色",14,this::cameraAux),0,-1,1,0);style(aux,Color.TRANSPARENT,MUTED);
        save=add(cameraBar,action("收录本面",15,this::take),0,-1,1.45f,8);
        solveButton=add(cameraBar,action("开始 AR 还原",15,this::commit),0,-1,1.45f,8);
        accent(solveButton);
        solveButton.setCompoundDrawablesWithIntrinsicBounds(new Glyph("play",DARK,dp(18)),null,null,null);
        solveButton.setPadding(dp(12),0,dp(12),0);
        manualActions=add(lower,box(true),-1,h,0,gap);
        manualAux=add(manualActions,action("",14,()->{if(fromAR)returnToScan();else clearAll();}),0,-1,1,0);
        manualSubmit=add(manualActions,action("",15,this::submitEditor),0,-1,1.55f,8);
        accent(manualSubmit);
        refresh();
        if(saved!=null&&saved.getByteArray("guide")!=null){
            beginGuide(saved);
        }
    }
    private void freeze(android.app.Dialog popup){
        dialog=true;blocking=popup;
        popup.setOnDismissListener(d->{
            if(blocking!=d)return;
            dialog=false;blocking=null;
            if(video&&guide==null&&!isFinishing()&&!isDestroyed())resetScan();
        });
    }
    private void confirmReplace(String question,Runnable what){
        boolean empty=true;
        for(int f=0;f<6;f++)if(!scan.untouched(state,f))empty=false;
        if(empty){what.run();return;}
        freeze(new AlertDialog.Builder(this).setTitle(question).setMessage("此操作会替换当前录入的颜色。")
            .setNegativeButton("取消",null).setPositiveButton("确定",(d,i)->what.run()).show());
    }
    private void clearAll(){
        confirmReplace(video?"重新扫描？":"清空六面？",()->{
            cancelRetake();blank();resetScan();refresh();
        });
    }
    private void selectManual(int f){
        face=f;focus=-1;chosen=f;pose.clear();resetScan();refresh();
    }
    private void cameraAux(){
        if(retaking>=0){cancelRetake();resetScan();refresh();return;}
        if(latest>=0&&!scan.filled(state,face))face=latest;
        edit();
    }
    private void take(){
        if(retaking>=0&&n==3&&scan.cells[4]!=retaking&&error==null){
            say("请对准选中面的中心色");return;
        }
        capture(false);
    }
    private void cancelRetake(){
        if(retaking<0)return;
        retaking=-1;auto=oldAuto;face=previousTarget;
    }
    private void review(int f){
        MiniFace tile=new MiniFace(f,true);
        FrameLayout area=new FrameLayout(this);
        int size=dp(Math.min(164,getResources().getConfiguration().screenHeightDp/3));
        area.addView(tile,new FrameLayout.LayoutParams(size,size,Gravity.CENTER));
        int index=0;while(index<6&&sequence[index]!=f)index++;
        freeze(new AlertDialog.Builder(this).setTitle("核对第 "+(index+1)+" 面").setView(area)
            .setNegativeButton("取消",null)
            .setNeutralButton("重拍",(d,i)->{
                cancelRetake();previousTarget=face;oldAuto=auto;retaking=face=f;auto=false;focus=-1;
                pose.clear();resetScan();refresh();
            })
            .setPositiveButton("手动修正",(d,i)->{cancelRetake();face=f;focus=-1;edit();}).show());
    }
    private void returnToScan(){
        if(n==2&&focus<0&&scan.filled(state,face)&&doneCount()<6)face=scan.next(state,face);
        useCamera();
    }
    private boolean arAvailable(){
        return fromAR&&!front&&checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED;
    }
    private void submitEditor(){
        if(doneCount()<6){
            int target=scan.next(state,face);
            if(face==target||scan.filled(state,target))say("请补全当前面");
            else selectManual(target);
            return;
        }
        requestGuide=arAvailable();inspect(true);
    }
    private void restoreColors(){
        if(original!=null){state=original;original=null;refresh();say("已撤销模拟修正");}
        else if(unaligned!=null){state=unaligned;modified();accepted=true;refresh();say("已恢复收录时的图案");}
        else confirmReplace("载入当前虚拟魔方的配色？",()->{modified();state=source.clone();previousFace=null;latest=-1;refresh();});
    }
    private void options(){
        java.util.ArrayList<String> rows=new java.util.ArrayList<>();
        java.util.ArrayList<Runnable> actions=new java.util.ArrayList<>();
        if(video){
            if(retaking<0){
                rows.add("自动连扫    ·    "+(auto?"已开启":"已关闭"));
                actions.add(()->{auto=!auto;resetScan();refresh();});
            }
            rows.add(front?"切换至后置相机":"切换至前置相机");
            actions.add(()->{front=!front;startCamera();});
            rows.add(scan.follow?"切换到固定框":"切换到自动找框");
            actions.add(()->{scan.follow=!scan.follow;size=0;cx=cy=.5f;resetScan();refresh();});
            if(!scan.follow){
                rows.add("调整固定框大小    ·    "+Math.round(100*SIZES[size])+"%");
                actions.add(()->{size=(size+1)%SIZES.length;cx=cy=.5f;resetScan();refresh();});
            }
        }else{
            if(original!=null||unaligned!=null||!fromAR){
                rows.add(original!=null?"撤销修正":unaligned!=null?"撤销拼合":"载入当前配色");
                actions.add(this::restoreColors);
            }
            rows.add("整面填"+Puzzle.COLORS[chosen]+"色");actions.add(()->{for(int i=0;i<n*n;i++)paintCell(i);refresh();});
            rows.add("当前面顺时针转 90°");actions.add(this::rotating);
        }
        if(retaking<0){
            rows.add("检查八角");actions.add(this::doctor);
            if(video||fromAR){rows.add(video?"重新扫描":"清空六面");actions.add(this::clearAll);}
        }
        rows.add("使用说明");actions.add(this::help);
        freeze(showMenu(video?"扫描选项":"填色工具",rows.toArray(new String[0]),actions.toArray(new Runnable[0])));
    }
    // The two tabs keep independent drafts. Stop the old feed before the
    // board changes size so no frame is delivered to the other order.
    private void switchOrder(int order){
        if(order==n||guide!=null||!video)return;
        cancelRetake();stop();
        Bundle old=new Bundle();saveDraft(old);
        n=order;scan=new Scan(n);scan.follow=true;pose=new ScanPose(n);
        source=Puzzle.clean(n);state=new byte[6*n*n];
        size=0;cx=cy=.5f;lastMessage=null;chosen=0;blank();
        System.arraycopy(Scan.ORDER,0,sequence,0,6);
        if(otherOrder!=null)restoreDraft(otherOrder);
        otherOrder=old;useCamera();
    }
    private void restoreDraft(Bundle b){
        face=b.getInt("face",2);chosen=b.getInt("color");state=b.getByteArray("state");
        front=b.getBoolean("front");size=b.getInt("size");latest=b.getInt("latest",-1);
        auto=b.getBoolean("auto",true);scan.follow=b.getBoolean("track",true);
        unaligned=b.getByteArray("raw");adjusted=b.getString("adjusted");
        accepted=b.getBoolean("accepted");focus=b.getInt("focus",-1);
        original=b.getByteArray("original");previousFace=b.getByteArray("prev");
        inReview=b.getBoolean("inReview");int[] seq=b.getIntArray("sequence");
        if(seq!=null)System.arraycopy(seq,0,sequence,0,6);
    }
    private void saveDraft(Bundle b){
        b.putInt("order",n);b.putInt("face",face);b.putInt("color",chosen);b.putByteArray("state",state);
        b.putBoolean("auto",auto);b.putBoolean("track",scan.follow);b.putByteArray("raw",unaligned);
        b.putString("adjusted",adjusted);b.putBoolean("accepted",accepted);b.putInt("focus",focus);
        b.putBoolean("front",front);b.putBoolean("video",video);b.putInt("size",size);b.putInt("latest",latest);
        b.putByteArray("original",original);b.putByteArray("prev",previousFace);
        b.putBoolean("inReview",inReview);b.putIntArray("sequence",sequence.clone());
    }
    private void blank(){
        Arrays.fill(state,(byte)-1);
        if(n==3)for(int i=0;i<6;i++)state[i*9+4]=(byte)i;
        modified();previousFace=null;latest=-1;face=2;savedAt=0;pose.clear();
    }
    private void help(){
        freeze(new AlertDialog.Builder(this).setTitle(video?"扫描说明":"填色说明")
            .setMessage(video?
                (n==3?"从任意一面开始，扫齐六面。中心色决定它是哪一面，换面不用按顺序。":"任选一面作为正面。按前、右、后、左、上、下的顺序翻动整颗魔方。")+
                "\n\n让一整面入框并停稳，换面时不要拧动单层。问号表示尚未看清，可挪动手指。需要时点右下角收录，点上方缩略图可核对、重拍或修正。\n\n遇到多个可行朝向，略微倾斜魔方露出邻面。后置连扫校验通过后直接进入 AR 还原，前置相机使用 3D 还原。":
                "点上方缩略图选面，按照方位提示选色、点格子。三阶的中心色固定。可通过更多操作旋转当前面、整面填色或检查八角。")
            .setPositiveButton("知道了",null).show());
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
        active=f;
        if(!video){orientation.setText((n==2?"二阶":"三阶")+" · "+name(f));for(MiniFace c:chips)c.invalidate();}
    }
    private void refresh(){
        if(board==null)return;
        int total=doneCount();
        if(n==3){
            // Presentation order only. The canonical six face indices are unchanged.
            int at=0;
            for(int i=0;i<6;i++)if(scan.filled(state,sequence[i])){
                int f=sequence[i];System.arraycopy(sequence,at,sequence,at+1,i-at);sequence[at++]=f;
            }
        }
        active=-1;indicate(face);
        title.setText(video?"AR 还原":"手动填色");
        selected(orderTwo,n==2);selected(orderThree,n==3);
        orderBar.setVisibility(video?View.VISIBLE:View.GONE);
        orientation.setVisibility(video?View.GONE:View.VISIBLE);
        progress.setText(total+" / 6 面");
        for(int i=0;i<6;i++){
            int f=video?sequence[i]:Scan.ORDER[i];
            boolean full=scan.filled(state,f);
            chips[i].setEnabled(!video||full);
            chips[i].setContentDescription(video?(full?"核对第 "+(i+1)+" 面":"未收录"):name(f)+(full?"，已填好":""));
            chips[i].invalidate();
        }
        int visible=video&&pose.face>=0?pose.face:face;
        showModel(visible,null,video&&pose.face>=0?pose.turns:0,0);
        colors.setVisibility(video?View.GONE:View.VISIBLE);
        cameraBar.setVisibility(video?View.VISIBLE:View.GONE);
        manualActions.setVisibility(video?View.GONE:View.VISIBLE);
        caption.setVisibility(video?View.VISIBLE:View.GONE);updateCaption();
        for(int f=0;f<6;f++){
            palette[f].setText(Puzzle.COLORS[f]);
            android.graphics.drawable.GradientDrawable d=shape(Puzzle.INK[f],12);
            if(chosen==f)d.setStroke(dp(3),f==0?MINT:WHITE);
            palette[f].setBackground(d);palette[f].setTextColor(DARK);
            palette[f].setSelected(chosen==f);
            palette[f].setAlpha(chosen==f?1f:.8f);
        }
        getWindow().setFlags(video?WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON:0,WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        info.setTextColor(MUTED);
        if(video){
            boolean ready=total==6&&retaking<0&&error==null;
            solveButton.setVisibility(ready?View.VISIBLE:View.GONE);
            solveButton.setText(front?"查看 3D 还原":inReview?"继续 AR 还原":"开始 AR 还原");
            save.setVisibility(ready?View.GONE:View.VISIBLE);
            aux.setText(retaking>=0?"取消重拍":"手动填色");
            boolean manual=!auto||error!=null;
            if(manual)accent(save);else style(save,0xff1a2c42,WHITE);
            save.setPadding(dp(15),0,dp(15),0);
            save.setCompoundDrawablesWithIntrinsicBounds(new Glyph("camera",manual?DARK:MINT,dp(19)),null,null,null);
            info.setText(error!=null?error:scanPrompt());
            save.setText(error==null?(retaking>=0?"重拍这一面":"收录本面"):"重试镜头");enabled(save,error!=null);
        }else{
            manualAux.setText(fromAR?"返回扫描":"清空六面");
            manualSubmit.setText(total<6?"下一面":arAvailable()?"开始 AR 还原":"查看 3D 还原");
            info.setText(focus>=0?"请核对圈出的格子，选色后点格子修改":original!=null?"正在模拟修正，请先核对实物":
                adjusted!=null?adjusted:axes(face).substring(name(face).length()).trim());
        }
        board.invalidate();
    }
    private String scanPrompt(){
        if(retaking>=0)return "对准要重拍的"+name(retaking);
        int total=doneCount();
        if(total==6)return "点缩略图可核对或重拍";
        if(n==2)return total==0?"任选一面作为正面":"翻到原来的"+Puzzle.LABEL[face]+"面";
        if(total==0)return "从任意一面开始，扫齐六面";
        return total==5?"翻到最后一面":"换一个没扫过的面";
    }
    private void updateCaption(){
        caption.setText((front?"前置":"后置")+(retaking>=0?" · 重拍":doneCount()==6?"":auto?" · 自动连扫":" · 手动收录")+
            (scan.follow?"":" · 固定框"));
    }
    private void edit(){
        if(retaking>=0){retaking=-1;auto=oldAuto;}
        video=false;stop();pose.clear();chosen=face;refresh();
    }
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
    private void preview3D(byte[] cube,int[] route){
        Intent player=new Intent(this,HomeActivity.class).putExtra("preview",true)
                .putExtra("n",n).putExtra("cube",cube.clone());
        if(route!=null)player.putExtra("route",route);
        startActivity(player);
    }
    private void sendToPlayer(byte[] cube){
        if(fromAR){preview3D(cube,null);return;}
        setResult(RESULT_OK,new Intent().putExtra("n",n).putExtra("cube",cube));finish();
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
        if(play){preview3D(updated,guide.remainingPath());return;}
        guide.release();stack.removeView(guide);guide=null;
        editor.setVisibility(View.VISIBLE);
        if(!Arrays.equals(state,updated)){
            state=updated.clone();modified();accepted=true;latest=-1;previousFace=null;
        }
        inReview=true;pose.clear();resetScan();refresh();
    }
    void parkSolvedCamera(){
        if(guide==null||!video)return;
        video=false;stop();getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    void finishToLanding(){
        if(!fromAR)startActivity(new Intent(this,LandingActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));
        finish();
    }
    void restartAR(){
        if(guide!=null){guide.release();stack.removeView(guide);guide=null;}
        stop();blank();editor.setVisibility(View.VISIBLE);useCamera();
    }
    @Override public void onBackPressed(){
        if(guide!=null)guide.leave();
        else if(!video&&fromAR&&checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)returnToScan();
        else super.onBackPressed();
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
    // Presentation adapter only. Do not modify the per-frame evidence, target
    // selection, timing, verification or automatic storage paths above.
    private void text(TextView v,String s){
        if(v==save){
            if(retaking>=0)s="重拍这一面";
            else if(s.startsWith("收录")||s.startsWith("重录"))s="收录本面";
        }else if(v==info){
            if(s.startsWith("已收录")||s.startsWith("已录 ")||s.startsWith("移近魔方")&&doneCount()==0||
                    s.startsWith("露出中心")&&scan.seen==0)s=scanPrompt();
            else if(s.startsWith("略倾露出"))s="略倾露出邻面，或点右下角核对";
            else if(s.startsWith("整面同色"))s="整面同色，点右下角收录";
            else if(s.contains("检查八角"))s="配色或朝向异常，请在更多里检查八角";
        }
        if(!s.contentEquals(v.getText()))v.setText(s);
    }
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
        super.onSaveInstanceState(b);saveDraft(b);b.putBundle("other",otherOrder);
        b.putInt("retaking",retaking);b.putInt("previousTarget",previousTarget);b.putBoolean("oldAuto",oldAuto);
    }
    /** Live progress slots follow capture order. Manual editing uses face indices. */
    private final class MiniFace extends View{
        final int slot;
        final boolean preview;
        final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
        MiniFace(int slot){this(slot,false);}
        MiniFace(int slot,boolean preview){
            super(InputActivity.this);this.slot=slot;this.preview=preview;
        }
        @Override protected void onDraw(Canvas c){
            int f=preview?slot:video?sequence[slot]:Scan.ORDER[slot];
            float w=getWidth(),h=getHeight();
            float side=Math.max(1,Math.min(w,h)-dp(preview?22:13)),u=side/n,ox=(w-side)*.5f,oy=(h-side)*.5f;
            boolean ok=scan.filled(state,f),selected=!preview&&(video?retaking==f:face==f);
            ink.setStyle(Paint.Style.FILL);ink.setColor(selected?ACTIVE:PANEL);
            c.drawRoundRect(1,1,w-1,h-1,dp(11),dp(11),ink);
            if(ok||preview){
                for(int i=0;i<n*n;i++){
                    int v=state[f*n*n+i];
                    float px=ox+(i%n)*u,py=oy+(i/n)*u,gap=Math.min(u*.08f,dp(1.8f));
                    ink.setColor(v<0?SOFT:Puzzle.INK[v]);
                    c.drawRoundRect(px+gap,py+gap,px+u-gap,py+u-gap,u*.12f,u*.12f,ink);
                }
            }else if(!video){
                ink.setColor(selected?MINT:WHITE);ink.setTextSize(dp(14));ink.setTextAlign(Paint.Align.CENTER);
                c.drawText(Puzzle.LABEL[f],w*.5f,h*.5f-(ink.ascent()+ink.descent())*.5f,ink);
            }
            if(selected||!ok&&video){
                ink.setColor(selected?MINT:0x5568809d);ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(dp(selected?1.5f:1f));
                float m=dp(1);c.drawRoundRect(m,m,w-m,h-m,dp(11),dp(11),ink);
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
                        scan.follow=false;updateCaption();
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
