package dev.cubecoach.vision;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.app.AlertDialog;
import android.graphics.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.Arrays;

public final class InputActivity extends Ui implements Feed.Listener {
    private static final int[] ABOVE={5,0,0,2,0,0}, RIGHT={1,5,1,1,2,4};
    private static final int[] SEQUENCE={2,1,5,4,0,3};
    static final byte[] DETECTED={-1,0,3,1,4,2,5};
    private byte[] state,source;
    private int n,face=2,chosen=0;
    private TextView[] tabs=new TextView[6],palette=new TextView[6];
    private TextView info,orientation,read,shoot,flip,fill;
    private Board board;
    private Feed feed;
    private boolean front=false,video=false,live=false;
    private String error;
    private Feed current(){return feed;}
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        n=getIntent().getIntExtra("n",3);source=getIntent().getByteArrayExtra("cube");
        state=new byte[6*n*n];blank();
        if(saved!=null){
            face=saved.getInt("face");chosen=saved.getInt("color");state=saved.getByteArray("state");front=saved.getBoolean("front");
        }
        LinearLayout root=root();
        boolean wide=getResources().getConfiguration().orientation==2;
        LinearLayout hdr=add(root,box(true),-1,48,0,0);
        hdr.setPadding(dp(12),0,dp(12),0);
        add(hdr,action("返回",13,this::finish),50,34,0,0);
        add(hdr,label("六面录入",18,WHITE,true),0,-1,1,10);
        add(hdr,action("载入当前",12,()->{stop();state=source.clone();refresh();}),70,34,0,4);
        add(hdr,action("清空",12,()->{stop();blank();refresh();}),44,34,0,4);
        add(hdr,action("?",15,this::help),32,34,0,4);
        LinearLayout body=add(root,box(wide),-1,0,1,0);
        LinearLayout top=add(body,box(false),wide?0:-1,wide?-1:0,1,0);
        top.setPadding(dp(12),dp(4),dp(12),0);
        LinearLayout bar=add(top,box(true),-1,38,0,0);
        for(int i=0;i<6;i++){
            int id=SEQUENCE[i];tabs[id]=item(bar,Puzzle.LABEL[id],13,()->{stop();face=id;refresh();},i==0?0:4);
        }
        orientation=add(top,label("",14,WHITE,true),-1,36,0,0);orientation.setGravity(Gravity.CENTER);
        board=add(top,new Board(),-1,0,1,0);
        info=add(top,label("",12,MUTED,false),-1,34,0,0);info.setGravity(Gravity.CENTER);
        LinearLayout lower=add(body,box(false),wide?0:-1,wide?-1:225,wide?1:0,0);
        lower.setPadding(dp(12),dp(5),dp(12),dp(12));
        LinearLayout controls=add(lower,box(true),-1,0,1,0);
        shoot=item(controls,"用相机",14,()->{if(video){stop();refresh();}else useCamera();},0);
        flip=item(controls,"转 90°",14,()->{if(video){front=!front;startCamera();}else rotating();},5);
        fill=item(controls,"整面填色",14,()->{
            if(video)acceptFrame();
            else {for(int i=0;i<n*n;i++)paintCell(i);refresh();}
        },5);
        LinearLayout colors=add(lower,box(true),-1,0,1.15f,10);
        for(int i=0;i<6;i++){
            int k=i;
            palette[k]=item(colors,Puzzle.COLORS[k],12,()->{stop();chosen=k;refresh();},k==0?0:5);
        }
        read=add(lower,label("",13,MUTED,false),-1,34,0,0);read.setGravity(Gravity.CENTER);
        LinearLayout end=add(lower,box(true),-1,0,1.1f,0);
        item(end,"下一面",14,()->{
            stop();int k=0;while(SEQUENCE[k]!=face)k++;face=SEQUENCE[(k+1)%6];refresh();
        },0);
        TextView done=add(end,action("校验并求解",15,this::commit),0,-1,1.6f,6);selected(done,true);
        refresh();
    }
    private void blank(){
        Arrays.fill(state,(byte)-1);
        if(n==3)for(int i=0;i<6;i++)state[i*9+4]=(byte)i;
    }
    private void help(){
        new AlertDialog.Builder(this).setTitle("保持每面朝向一致")
        .setMessage("没有实物时，可以点「载入当前」，核对或修改主界面的六面颜色。\n\n实物按前、右、后、左、上、下依次录入。每次正对要录入的面，让提示中的相邻面朝上、朝右。只翻整颗，期间不要拧层。\n\n三阶约定白上、绿前、红右。二阶无中心，先选定前面和上面，用相邻面的方向保持参照。两阶都使用白黄、红橙、绿蓝相对的标准配色。\n\n点颜色再点格子，三阶中心不可改。相机读取后可手动修正，纯色面可用整面填色。相机画面不镜像，不保存、不上传。")
        .setPositiveButton("明白",null).show();
    }
    private void paintCell(int i){if(!(n==3&&i==4))state[face*n*n+i]=(byte)chosen;}
    private void rotating(){
        byte[] copy=state.clone();int a=n*n*face;
        for(int k=0;k<n*n;k++)state[a+k%n*n+n-1-k/n]=copy[a+k];
        refresh();
    }
    private void refresh(){
        if(board==null)return;
        int[] counts=new int[6];int filled=0;
        for(byte s:state)if(s>=0){counts[s]++;filled++;}
        for(int f=0;f<6;f++){
            boolean all=true;
            for(int j=0;j<n*n;j++)all&=state[f*n*n+j]>=0;
            tabs[f].setText(Puzzle.LABEL[f]+(all?" ✓":""));
            selected(tabs[f],face==f);
            palette[f].setText((chosen==f?"✓ ":"")+Puzzle.COLORS[f]+counts[f]);
            style(palette[f],Puzzle.INK[f],DARK);
            palette[f].setAlpha(chosen==f?1f:.78f);
        }
        orientation.setText(Puzzle.LABEL[face]+"面朝镜头    ↑ "+Puzzle.LABEL[ABOVE[face]]+"面朝上    → "+Puzzle.LABEL[RIGHT[face]]+"面朝右");
        info.setText(error!=null?error:video?"整面朝向镜头，稳定后点「采用本面」":"先选下方颜色，再点格子。数字表示已填数量");
        read.setText("已填 "+filled+" / "+state.length+" 格    每种颜色应有 "+n*n+" 格");
        shoot.setText(video?"回到填色":"用相机");flip.setText(video?(front?"换后置":"换前置"):"转 90°");
        fill.setText(video?"采用本面":"整面填色");enabled(fill,!video||board.locked);
        board.invalidate();
    }
    private void commit(){
        stop();refresh();int err=Puzzle.check(n,state);
        if(err!=0){say(Puzzle.error(err));return;}
        setResult(RESULT_OK,new Intent().putExtra("cube",state));finish();
    }
    private void useCamera(){
        if(checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED) startCamera();
        else requestPermissions(new String[]{Manifest.permission.CAMERA},1);
    }
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){
        super.onRequestPermissionsResult(r,p,g);
        if(r==1&&g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED){video=true;if(live)startCamera();}
        else say("没有开启相机，仍可手动填色。");
    }
    private void startCamera(){
        stop();video=true;refresh();
        if(!live)return;
        feed=new Feed(this,false,front,n,getWindowManager().getDefaultDisplay().getRotation()*90,this);
        feed.start();
    }
    private void stop(){
        if(feed!=null){feed.close();feed=null;}
        video=false;error=null;
        if(board!=null){board.locked=false;board.image=null;}
    }
    @Override public void frame(int[] pixels,int w,int h,int[] r,int fps){
        if(!video)return;
        if(board.image==null||board.image.getWidth()!=w)
            board.image=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        board.image.setPixels(pixels,0,w,0,0,w,h);
        board.locked=r[0]==2;
        System.arraycopy(r,0,board.result,0,r.length);
        enabled(fill,board.locked);
        info.setText(board.locked?"已锁定，请核对颜色再采用":r[0]==1?"正在稳定…":"寻找彩色方格，纯色面请手动填色");
        board.invalidate();
    }
    @Override public void error(String reason){error=reason;board.locked=false;refresh();}
    private void acceptFrame(){
        if(!board.locked)return;
        if(n==3&&DETECTED[board.result[16]]!=face){say("中心色应为"+Puzzle.COLORS[face]+"，请核对所选面。");return;}
        for(int i=0;i<n*n;i++)state[face*n*n+i]=DETECTED[board.result[i+12]];
        stop();refresh();
    }
    @Override protected void onResume(){super.onResume();live=true;if(video&&current()==null)startCamera();}
    @Override protected void onPause(){live=false;stop();refresh();super.onPause();}
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);b.putInt("face",face);b.putInt("color",chosen);b.putByteArray("state",state);
    }
    private final class Board extends View{
        final Paint pen=new Paint(3);
        final int[] result=new int[35];Bitmap image;boolean locked;
        final RectF frame=new RectF();
        Board(){super(InputActivity.this);setBackground(shape(PANEL,16));}
        @Override protected void onDraw(Canvas c){
            int w=getWidth(),h=getHeight();
            if(video){
                if(image==null)return;
                float s=Math.min((w-2f)/image.getWidth(),(h-2f)/image.getHeight());
                float x=(w-image.getWidth()*s)*.5f,y=(h-image.getHeight()*s)*.5f;
                frame.set(x,y,w-x,h-y);pen.setColor(WHITE);c.drawBitmap(image,null,frame,pen);
                if(result[2]>0){
                    pen.setColor(locked?MINT:0xffffc964);pen.setStrokeWidth(dp(2));
                    for(int i=0;i<4;i++){
                        int a=4+i*2,b=4+(i+1)%4*2;
                        c.drawLine(x+s*result[a],y+s*result[a+1],x+s*result[b],y+s*result[b+1],pen);
                    }
                    for(int k=0;k<n*n;k++){
                        int col=DETECTED[result[12+k]];if(col<0)continue;
                        float a=(k%n+.5f)/n,b=(k/n+.5f)/n;
                        float cx=x+s*(result[4]+(result[6]-result[4])*a+(result[10]-result[4])*b);
                        float cy=y+s*(result[5]+(result[7]-result[5])*a+(result[11]-result[5])*b);
                        pen.setColor(BG);c.drawCircle(cx,cy,dp(6),pen);
                        pen.setColor(Puzzle.INK[col]);c.drawCircle(cx,cy,dp(4),pen);
                    }
                }
            }else{
                float side=Math.min(w,h)*.87f,u=side/n;
                frame.set((w-side)/2,(h-side)/2,(w+side)/2,(h+side)/2);
                for(int i=0;i<n*n;i++){
                    float x=frame.left+(i%n)*u,y=frame.top+(i/n)*u;int col=state[face*n*n+i];
                    pen.setColor(col<0?0xff30455e:Puzzle.INK[col]);
                    c.drawRoundRect(x+dp(2),y+dp(2),x+u-dp(2),y+u-dp(2),u*.13f,u*.13f,pen);
                    if(col<0||(n==3&&i==4)){
                        pen.setColor(col<0?0xff92a9c4:DARK);pen.setTextSize(u*.24f);pen.setTextAlign(Paint.Align.CENTER);
                        c.drawText(col<0?"+":Puzzle.LABEL[face],x+u/2,y+.58f*u,pen);
                    }
                }
            }
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            if(video)return false;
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
