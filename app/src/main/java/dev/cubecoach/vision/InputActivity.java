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
    private LinearLayout colors,cameraBar;
    private Board board;
    private Scan scan;
    private Feed feed;
    private boolean front,video,live,requesting,auto,dialog,drag;
    private long savedAt;
    private String error,lastMessage;
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        n=getIntent().getIntExtra("n",3);
        if(n!=2&&n!=3)n=3;
        source=getIntent().getByteArrayExtra("cube");
        if(source==null||source.length!=6*n*n)source=Puzzle.clean(n);
        state=new byte[6*n*n];scan=new Scan(n);blank();
        video=getIntent().getBooleanExtra("camera",false);
        if(saved!=null){
            face=saved.getInt("face");chosen=saved.getInt("color");state=saved.getByteArray("state");
            front=saved.getBoolean("front");video=saved.getBoolean("video");size=saved.getInt("size");latest=saved.getInt("latest",-1);
            original=saved.getByteArray("original");previousFace=saved.getByteArray("prev");
        }
        LinearLayout root=root();
        boolean wide=getResources().getConfiguration().orientation==2;
        boolean compact=getResources().getConfiguration().screenHeightDp<640;
        LinearLayout hdr=add(root,box(true),-1,46,0,0);
        hdr.setPadding(dp(12),0,dp(12),0);
        add(hdr,action("返回",13,this::finish),46,33,0,0);
        title=add(hdr,label("",18,WHITE,true),0,-1,1,9);
        load=add(hdr,action("载入当前",12,()->{
            if(original!=null){state=original;original=null;refresh();say("已撤销模拟修正");}
            else confirmReplace("载入主界面的六面颜色？",()->{state=source.clone();original=previousFace=null;latest=-1;refresh();});
        }),66,33,0,4);
        clear=add(hdr,action("清空",12,()->confirmReplace("清除已录入的六面？",()->{blank();refresh();})),43,33,0,4);
        add(hdr,action("?",15,this::help),32,33,0,4);
        LinearLayout body=add(root,box(wide),-1,0,1,0);
        LinearLayout top=add(body,box(false),wide?0:-1,wide?-1:0,1,0);
        top.setPadding(dp(11),0,dp(11),0);
        LinearLayout bar=add(top,box(true),-1,35,0,0);
        for(int k=0;k<6;k++){
            final int f=Scan.ORDER[k];
            tabs[f]=item(bar,Puzzle.LABEL[f],13,()->{face=f;resetScan();refresh();},k==0?0:4);
        }
        orientation=add(top,label("",14,WHITE,true),-1,33,0,0);orientation.setGravity(Gravity.CENTER);
        board=add(top,new Board(),-1,0,1,0);
        info=add(top,label("",13,MUTED,false),-1,32,0,0);info.setGravity(Gravity.CENTER);
        LinearLayout lower=add(body,box(false),wide?0:-1,wide?-1:(compact?188:216),wide?1:0,0);
        lower.setPadding(dp(11),0,dp(11),dp(10));
        LinearLayout controls=add(lower,box(true),-1,0,1,0);
        shoot=item(controls,"用相机",14,()->{if(video){
            if(latest>=0&&!scan.filled(state,face))face=latest;
            edit();
        }else{
            if(scan.filled(state,face)&&doneCount()<6)face=scan.next(state,face);
            video=true;useCamera();
        }},0);
        flip=item(controls,"转 90°",14,()->{if(video){front=!front;startCamera();}else rotating();},5);
        fill=item(controls,"整面填色",14,()->{
            if(video){size=(size+1)%SIZES.length;cx=cy=.5f;resetScan();refresh();}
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
        LinearLayout end=add(lower,box(true),-1,0,1,0);
        item(end,"下一面",13,()->{
            int i=0;while(Scan.ORDER[i]!=face)i++;
            face=Scan.ORDER[(i+1)%6];resetScan();refresh();
        },0);
        item(end,"检查八角",13,this::doctor,5);
        TextView done=add(end,action("校验并求解",14,this::commit),0,-1,1.42f,5);
        selected(done,true);
        refresh();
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
        original=previousFace=null;latest=-1;face=2;savedAt=0;
    }
    private void help(){
        dialog=true;
        new AlertDialog.Builder(this).setTitle("把色块中心对准圆点")
            .setMessage("让整个面填满取景框，保持正对、光线均匀。拖动调整框的位置，点「框」切换大小。圆点显示实时颜色，问号表示暂时读不清。\n\n三阶按中心色自动分面。前绿、右红、后蓝、左橙、上白、下黄，请按取景框上方的提示确定朝向。例如扫红心时，白心朝上，蓝心朝右。二阶没有中心，请先记住前面和上面，按提示依次翻面，别拧层。\n\n默认点一次收录，自动进入下一面。开启「连扫」后，稳定约一秒会自动收录符合条件的新面。纯色、相同图案、弱边界或颜色存疑时请点按收录并检查。\n\n点「核对填色」可转动图案、改色或检查八角。相机画面仅在本机内存处理。")
            .setPositiveButton("明白",null).setOnDismissListener(d->{dialog=false;resetScan();}).show();
    }
    private void paintCell(int i){if(!(n==3&&i==4)){state[face*n*n+i]=(byte)chosen;original=null;}}
    private void rotating(){
        byte[] copy=state.clone();int a=n*n*face;
        for(int k=0;k<n*n;k++)state[a+k%n*n+n-1-k/n]=copy[a+k];
        original=null;refresh();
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
        active=f;orientation.setText(axes(f));
        for(int i=0;i<6;i++)selected(tabs[i],f==i);
    }
    private void refresh(){
        if(board==null)return;
        int[] counts=new int[6];int filled=0;
        for(byte s:state)if(s>=0){counts[s]++;filled++;}
        for(int f=0;f<6;f++)tabs[f].setText(Puzzle.LABEL[f]+(scan.filled(state,f)?" ✓":""));
        active=-1;indicate(face);
        title.setText(video?"相机录入   "+doneCount()+" / 6":"六面录入");
        load.setVisibility(video?View.GONE:View.VISIBLE);clear.setVisibility(video?View.GONE:View.VISIBLE);
        load.setText(original!=null?"撤销修正":"载入当前");
        cameraBar.setVisibility(video?View.VISIBLE:View.GONE);colors.setVisibility(video?View.GONE:View.VISIBLE);
        for(int f=0;f<6;f++){
            palette[f].setText((chosen==f?"✓ ":"")+Puzzle.COLORS[f]+counts[f]);
            style(palette[f],Puzzle.INK[f],DARK);
            palette[f].setAlpha(chosen==f?1f:.78f);
        }
        shoot.setText(video?"核对填色":"用相机");flip.setText(video?(front?"换后置":"换前置"):"转 90°");
        fill.setText(video?"框 "+Math.round(100*SIZES[size])+"%":"整面填色");
        autoButton.setText(auto?"连扫 · 开":"连扫 · 关");selected(autoButton,auto);
        getWindow().setFlags(video?WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON:0,WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        info.setTextColor(MUTED);read.setTextColor(original!=null?GOLD:MUTED);
        if(video){
            info.setText(error!=null?error:"让色块中心对准圆点，可拖动取景框");
            read.setText("下一面建议拍 "+name(face)+" · 只翻整颗，别拧层");
            save.setText(error==null?"等待画面":"重试镜头");enabled(save,error!=null);
        }else{
            info.setText("先选颜色再点格子。数字是该颜色已填数量");
            read.setText(original!=null?"模拟修正中 · 核对实物后再按解法操作":"已填 "+filled+" / "+state.length+" 格    每色应有 "+n*n+" 格");
        }
        board.invalidate();
    }
    private void edit(){video=false;auto=false;stop();refresh();}
    private void doctor(){
        if(video)edit();
        CornerDoctor.show(this,n,state,corrected->{
            original=state.clone();
            for(int i=0;i<state.length;i++)if(state[i]!=corrected[i]){face=i/(n*n);break;}
            state=corrected;refresh();
        });
    }
    private void commit(){
        if(video)edit();
        int err=Puzzle.check(n,state);
        if(err==4||err==5){doctor();return;}
        if(err!=0){
            if(err==1)for(int f:Scan.ORDER)if(!scan.filled(state,f)){face=f;break;}
            refresh();say(Puzzle.error(err));return;
        }
        if(original!=null){
            new AlertDialog.Builder(this).setTitle("使用模拟修正后的局面？")
                .setMessage("实物需要与屏幕上的六面一致。若只想试算，可以先看解法，暂不操作实物。")
                .setNegativeButton("再核对",null).setPositiveButton("试算解法",(d,i)->submit()).show();
        }else submit();
    }
    private void submit(){setResult(RESULT_OK,new Intent().putExtra("cube",state));finish();}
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
        feed.start();
    }
    private void resetScan(){scan.reset();if(save!=null&&video)enabled(save,false);if(board!=null)board.invalidate();}
    private void stop(){
        if(feed!=null){feed.close();feed=null;}
        error=null;drag=false;resetScan();board.image=null;
    }
    @Override public boolean useTracker(){return false;}
    @Override public void frame(int[] pixels,int w,int h,int[] r,int fps){
        if(!video||!live||dialog||error!=null)return;
        if(board.image==null||board.image.getWidth()!=w||board.image.getHeight()!=h)
            board.image=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        board.image.setPixels(pixels,0,w,0,0,w,h);
        long t=SystemClock.elapsedRealtime();
        scan.push(pixels,w,h,cx,cy,SIZES[size],t);
        int f=scan.target(face);
        boolean sameAsLast=Arrays.equals(previousFace,scan.cells);
        boolean known=scan.filled(state,f);
        boolean good=scan.stable&&!drag;
        boolean smart=scan.mayAutoSave(state,f,previousFace);
        boolean recent=t-savedAt<1250&&lastMessage!=null;
        boolean possible=scan.fits(state,f);
        if(n==3&&scan.cells[4]>=0)indicate(f);
        else indicate(face);
        String status;
        if(recent)status=lastMessage;
        else if(scan.seen==0)status="读不到颜色 · 请补光或靠近魔方";
        else if(scan.seen<n*n||scan.quality<n*n)status="读清 "+scan.quality+" / "+n*n+" 格 · 对准圆点，避开反光";
        else if(!good)status="正在读色 · 保持正对，稍停一下";
        else if(known)status="已录过"+name(f)+(f==face?" · 确认后可重录":" · 请换到"+name(face));
        else if(sameAsLast)status="和上一面相同 · 翻面或手动确认";
        else if(!possible)status="某种颜色数量过多 · 点按后核对";
        else if(scan.solid)status="整面同色 · 请确认后点按收录";
        else if(!scan.aligned)status="边界不明显 · 核对颜色后点按收录";
        else if(auto&&!scan.untouched(state,f))status="已有手动填色 · 点按确认替换";
        else if(auto)status="已稳定 · 保持朝向，准备收录";
        else status="已读清 "+scan.seen+" 格 · 核对朝向后收录";
        text(info,status);info.setTextColor(recent||good&&possible&&scan.aligned&&!known?MINT:GOLD);
        String destination;
        if(known&&f!=face)destination="下一面拍 "+name(face)+" · 只翻整颗，别拧层";
        else if(n==3&&scan.cells[4]>=0)destination=Puzzle.COLORS[f]+"色中心 → "+Puzzle.LABEL[f]+"面 · 核对上方朝向";
        else destination=(n==3?"建议拍 ":"当前是 ")+name(face)+" · 只翻整颗，别拧层";
        text(read,destination);
        enabled(save,true);
        text(save,scan.seen==0?"定格核对":known?"重录"+Puzzle.LABEL[f]+"面":
            scan.seen<n*n?"定格补色":"收录"+Puzzle.LABEL[f]+"面");
        board.invalidate();
        if(auto&&good&&smart&&t-savedAt>1450)capture(true);
    }
    private void text(TextView v,String s){if(!s.contentEquals(v.getText()))v.setText(s);}
    @Override public void error(String message){error=message;resetScan();refresh();}
    private void capture(boolean automatic){
        if(error!=null){useCamera();return;}
        if(!video||board.image==null||dialog||drag)return;
        int f=scan.target(face);
        byte[] snapshot=scan.cells.clone();
        boolean check=scan.seen!=n*n || scan.quality!=n*n || !scan.fits(state,f);
        if(!scan.untouched(state,f)||check||scan.solid||Arrays.equals(snapshot,previousFace)){
            if(automatic)return;
            dialog=true;
            String msg=(!scan.untouched(state,f)?"会替换这一面的旧记录。\n":"")+
                (scan.seen!=n*n?"未读清的格子将留空，请手动补色。":
                 !scan.fits(state,f)?"有颜色超出应有数量，请检查已录入的面。":
                 scan.solid?"请确认是整面同色的魔方。":Arrays.equals(snapshot,previousFace)?"与上一面图案一致，请确认已翻面。":"请确认每格颜色和朝向。");
            new AlertDialog.Builder(this).setTitle("录入"+name(f)+"？").setMessage(msg)
                .setNegativeButton("重拍",null).setPositiveButton("录入并核对",(d,i)->storeFace(f,snapshot,true))
                .setOnDismissListener(d->{dialog=false;resetScan();}).show();
        }else storeFace(f,snapshot,check);
    }
    private void storeFace(int f,byte[] snapshot,boolean review){
        original=null;
        for(int i=0;i<n*n;i++)if(!(n==3&&i==4))state[f*n*n+i]=snapshot[i];
        previousFace=snapshot;latest=face=f;
        savedAt=SystemClock.elapsedRealtime();
        board.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        if(review||doneCount()==6){
            edit();say(review?"请核对"+name(f)+"，点格子修正":"六面已收录，请校验或检查八角");return;
        }
        face=scan.next(state,f);
        lastMessage="已录 "+name(f)+"   ·   下一面拍 "+name(face);
        resetScan();refresh();info.setText(lastMessage);
    }
    @Override protected void onResume(){super.onResume();live=true;if(video&&feed==null&&!requesting)useCamera();}
    @Override protected void onPause(){live=false;stop();super.onPause();}
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);b.putInt("face",face);b.putInt("color",chosen);b.putByteArray("state",state);
        b.putBoolean("front",front);b.putBoolean("video",video);b.putInt("size",size);b.putInt("latest",latest);
        b.putByteArray("original",original);b.putByteArray("prev",previousFace);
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
                float s=Math.min((float)w/image.getWidth(),(float)h/image.getHeight());
                float x=(w-image.getWidth()*s)*.5f,y=(h-image.getHeight()*s)*.5f;
                bounds.set(x,y,w-x,h-y);pen.setColor(WHITE);c.drawBitmap(image,null,bounds,pen);
                if(scan.side<=0)return;
                frame.set(x+s*scan.x,y+s*scan.y,x+s*(scan.x+scan.side),y+s*(scan.y+scan.side));
                float l=frame.left,t=frame.top,b=frame.bottom,r=frame.right,u=frame.width()/n;
                pen.setStyle(Paint.Style.FILL);pen.setColor(0x66081220);
                c.drawRect(x,y,w-x,t,pen);c.drawRect(x,b,w-x,h-y,pen);
                c.drawRect(x,t,l,b,pen);c.drawRect(r,t,w-x,b,pen);
                pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(dp(1));
                pen.setColor(0xabffffff);
                for(int i=1;i<n;i++){
                    c.drawLine(l+i*u,t,l+i*u,b,pen);c.drawLine(l,t+i*u,r,t+i*u,pen);
                }
                pen.setStrokeWidth(dp(2));pen.setColor(scan.stable?MINT:WHITE);
                c.drawRoundRect(frame,dp(5),dp(5),pen);
                float radius=Math.min(dp(13),u*.235f);
                for(int i=0;i<n*n;i++){
                    int color=scan.cells[i];
                    float a=l+(i%n+.5f)*u,d=t+(i/n+.5f)*u;
                    pen.setStyle(Paint.Style.FILL);pen.setColor(0xee0b1324);c.drawCircle(a,d,radius+dp(2),pen);
                    pen.setColor(color<0?SOFT:Puzzle.INK[color]);c.drawCircle(a,d,radius,pen);
                    String symbol=color<0?"?":Puzzle.COLORS[color];
                    labelAt(c,symbol,a,d,color<0||color==5||color==1?WHITE:BG,radius*1.05f);
                    if(scan.measurements[9+i]<72){
                        pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(dp(2));pen.setColor(GOLD);
                        c.drawCircle(a,d,radius+dp(2),pen);
                    }
                }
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
                }else if(e.getAction()==MotionEvent.ACTION_MOVE&&drag){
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
