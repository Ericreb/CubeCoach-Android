package dev.cubecoach.vision;

import android.animation.*;
import android.os.*;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.*;
import android.view.*;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.*;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

public final class HomeActivity extends Ui {
    private static final ExecutorService POOL=Executors.newSingleThreadExecutor();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Random rng=new Random();
    private CubeView cube;
    private LinearLayout automatic,manual,steps;
    private HorizontalScrollView strip;
    private TextView two,three,go,prev,next,modeA,modeB,hint,status,speed,headline,count,rewind,solveButton;
    private final TextView[] faces=new TextView[6];
    private byte[] state,base;
    private int[] path;
    private int n=3,idx,serial,face=1,pace=1;
    private boolean free,thinking,auto,failed;
    private final int[] duration={1080,610,296};
    private final String[] speedName={"慢速","常速","快速"};
    private ValueAnimator anim;
    private final Runnable pulse=()->{if(auto&&anim==null)advance(1);};

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        if(saved!=null){
            n=saved.getInt("n",3);state=saved.getByteArray("s");base=saved.getByteArray("b");
            idx=saved.getInt("i");path=saved.getIntArray("p");face=saved.getInt("f",1);
            free=saved.getBoolean("free");pace=saved.getInt("pace",1);
        }
        if(state==null)state=Puzzle.mixed(n,rng);
        build();
        if(saved!=null)cube.view(saved.getFloat("yaw",.61f),saved.getFloat("pitch",.47f));
        cube.set(n,state);
        if(path!=null)fillSteps();else if(!free)calculate();
        refresh();
    }
    private void build(){
        LinearLayout root=root();
        LinearLayout header=add(root,box(true),-1,58,0,0);
        header.setPadding(dp(14),0,dp(14),0);
        ImageView logo=add(header,new ImageView(this),29,29,0,0);
        logo.setImageResource(R.drawable.mark);
        add(header,label("CubeCoach",19,WHITE,true),0,38,1,7);
        two=add(header,action("二阶",14,()->change(2)),52,34,0,6);
        three=add(header,action("三阶",14,()->change(3)),52,34,0,4);
        TextView help=add(header,action("?",16,this::help),34,34,0,8);
        help.setContentDescription("操作说明");
        boolean wide=getResources().getConfiguration().orientation==2;
        boolean compact=getResources().getConfiguration().screenHeightDp<650;
        LinearLayout main=add(root,box(wide),-1,0,1,0);
        LinearLayout play=add(main,box(false),wide?0:-1,wide?-1:0,1,0);
        play.setPadding(dp(14),0,dp(14),0);
        cube=add(play,new CubeView(this),-1,0,1,0);
        cube.twist=m->{if(free&&anim==null){face=m/3;spin(m%3);}};
        cube.listener=f->{if(free&&anim==null){face=f;refresh();}};
        LinearLayout toolbar=add(play,box(true),-1,36,0,0);
        add(toolbar,action("视角复位",12,()->cube.view(.61f,.47f)),67,34,0,0);
        status=add(toolbar,label("",12,MUTED,false),0,34,1,4);status.setGravity(Gravity.CENTER);
        add(toolbar,action("重新打乱",12,this::shuffle),70,34,0,4);
        LinearLayout lower=add(main,box(false),wide?0:-1,wide?-1:(compact?260:302),wide?1.08f:0,0);
        lower.setPadding(dp(12),dp(wide?2:10),dp(12),dp(10));
        LinearLayout menu=add(lower,box(true),-1,39,0,0);
        modeA=item(menu,"快速还原",14,()->switchMode(false),0);
        modeB=item(menu,"自由转动",14,()->switchMode(true),5);
        item(menu,"六面录入",14,this::input,5);
        automatic=add(lower,box(false),-1,0,1,9);
        manual=add(lower,box(false),-1,0,1,9);
        for(LinearLayout v:new LinearLayout[]{automatic,manual}){
            v.setPadding(dp(13),dp(10),dp(13),dp(11));v.setBackground(shape(PANEL,19));
        }
        LinearLayout line=add(automatic,box(true),-1,0,1,0);
        headline=add(line,label("",19,WHITE,true),0,-1,1,0);
        count=add(line,label("",13,MINT,true),70,-1,0,4);count.setGravity(Gravity.CENTER|Gravity.END);
        hint=add(automatic,label("",12,MUTED,false),-1,22,0,0);
        strip=add(automatic,new HorizontalScrollView(this),-1,0,1.1f,5);
        strip.setHorizontalScrollBarEnabled(false);
        steps=box(true);strip.addView(steps,new FrameLayout.LayoutParams(-2,-1));
        LinearLayout actions=add(automatic,box(true),-1,0,1.15f,8);
        prev=item(actions,"上一步",14,()->{settle();advance(-1);},0);
        go=add(actions,action("自动还原",16,this::startStop),0,-1,1.8f,6);
        next=item(actions,"下一步",14,()->{settle();advance(1);},6);
        LinearLayout options=add(automatic,box(true),-1,33,0,5);
        rewind=item(options,"回到起点",12,()->seek(0),0);
        speed=item(options,speedName[pace],12,()->{pace=(pace+1)%3;speed.setText(speedName[pace]);},6);
        style(rewind,0,MUTED);style(speed,0,MUTED);
        TextView tip=add(manual,label("点选一面，再按正对该面的方向转动",13,MUTED,false),-1,25,0,0);
        tip.setGravity(Gravity.CENTER);
        LinearLayout parts=add(manual,box(true),-1,0,1,5);
        for(int k=0;k<6;k++){
            final int f=k;
            faces[k]=item(parts,Puzzle.LABEL[f]+" "+Puzzle.LETTERS.charAt(f),14,()->{settle();face=f;refresh();},f==0?0:4);
        }
        LinearLayout moves=add(manual,box(true),-1,0,1,8);
        item(moves,"逆时针 90°",14,()->spin(2),0);
        item(moves,"转 180°",14,()->spin(1),5);
        item(moves,"顺时针 90°",14,()->spin(0),5);
        LinearLayout manualBar=add(manual,box(true),-1,0,1.05f,8);
        item(manualBar,"复原到整色",13,()->{settle();state=Puzzle.clean(n);forget();cube.set(n,state);refresh();},0);
        solveButton=add(manualBar,action("计算还原",15,()->switchMode(false)),0,-1,1.6f,6);
        selected(solveButton,true);
    }
    private void help(){
        pause();
        new AlertDialog.Builder(this).setTitle("从打乱到还原")
            .setMessage("快速还原时，拖动可以从任意方向观察。自由转动时，拖动空白处改变视角，沿外排划动可以拧层。\n\n快速还原会读取六面的颜色重新计算。高亮显示即将转动的层。点步骤符号可跳到那一步之前，随后用「下一步」查看。\n\n自由转动时可以点选看得到的面，也可以点下方的面名。上、右、前、下、左、后均以初始视角为准。顺时针是正对该面时的方向，背面尤其要注意。\n\nU、R、F、D、L、B 各代表一面。带 ′ 表示逆时针，带 2 表示转 180°。\n\n六面录入可手工填色或用镜头读取。三阶使用白上、绿前、红右的配色。")
            .setPositiveButton("知道了",null).show();
    }
    private void input(){
        settle();
        startActivityForResult(new Intent(this,InputActivity.class).putExtra("n",n).putExtra("cube",state),11);
    }
    @Override protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);
        if(req==11&&result==RESULT_OK&&data!=null){
            byte[] s=data.getByteArrayExtra("cube");if(s==null||Puzzle.check(n,s)!=0)return;
            forget();state=s;free=false;cube.set(n,state);cube.view(.61f,.47f);calculate();
        }
    }
    private void forget(){
        pause();serial++;idx=0;path=null;base=null;thinking=failed=false;steps.removeAllViews();
    }
    private void settle(){
        auto=false;handler.removeCallbacks(pulse);
        if(anim!=null)anim.end();
        refresh();
    }
    private void change(int order){
        if(order==n)return;
        settle();
        n=order;shuffle();
    }
    private void shuffle(){
        settle();
        forget();state=Puzzle.mixed(n,rng);cube.set(n,state);cube.view(.61f,.47f);
        if(!free)calculate();else refresh();
    }
    private void switchMode(boolean manualMode){
        settle();free=manualMode;
        if(!free&&path==null&&!thinking)calculate();else refresh();
    }
    private void calculate(){
        forget();thinking=true;refresh();
        final int job=++serial,order=n;
        final byte[] sample=state.clone();
        POOL.execute(()->{
            final int[] answer=Puzzle.solve(order,sample);
            handler.post(()->{
                if(job!=serial||isDestroyed())return;
                thinking=false;
                if(answer==null||(answer.length>0&&answer[0]<0)){
                    failed=true;say(Puzzle.error(answer==null?9:-answer[0]));refresh();return;
                }
                base=sample;path=answer;idx=0;fillSteps();refresh();
            });
        });
    }
    private void fillSteps(){
        steps.removeAllViews();
        for(int i=0;i<path.length;i++){
            final int target=i;
            TextView t=add(steps,action(Puzzle.code(path[i]),15,()->seek(target)),42,-1,0,i==0?0:5);
            t.setContentDescription("第 "+(i+1)+" 步，"+Puzzle.LABEL[path[i]/3]+"面"+Puzzle.action(path[i]));
        }
        if(path.length==0)add(steps,label("可以重新打乱，或在自由转动中自己出题。",13,MUTED,false),-2,-1,0,0);
    }
    private void refresh(){
        selected(two,n==2);selected(three,n==3);
        automatic.setVisibility(free?View.GONE:View.VISIBLE);manual.setVisibility(free?View.VISIBLE:View.GONE);
        style(modeA,free?SOFT:ACTIVE,free?MUTED:MINT);style(modeB,!free?SOFT:ACTIVE,!free?MUTED:MINT);
        cube.allowTurn=free;
        status.setText(free?"划外排拧层 · 拖空白转视角":"拖动魔方查看六面");
        if(free){
            for(int i=0;i<6;i++)style(faces[i],i==face?Puzzle.INK[i]:SOFT,i==face?BG:WHITE);
            cube.highlight(face);return;
        }
        int len=path==null?0:path.length;
        boolean done=path!=null&&idx==len;
        int m=idx<len?path[idx]:-1;
        cube.highlight(m>=0?m/3:-1);
        headline.setText(thinking?"正在计算六面…":failed?"暂时无法求解":done?"六面已还原":m<0?"准备中":Puzzle.LABEL[m/3]+"面  "+Puzzle.action(m));
        headline.setTextColor(done?MINT:WHITE);
        count.setText(path==null?"":idx+" / "+len+" 步");
        hint.setText(thinking?"首次生成搜索表，稍等片刻":failed?"请重新输入六面的颜色":done?"每面颜色一致，已验证完成":"正对转动面看方向，点符号可跳转");
        go.setText(thinking?"计算中":failed?"重试":auto?"暂停":done?(len==0?"打乱魔方":"重新播放"):idx==0?"自动还原":"继续还原");
        selected(go,true);
        enabled(go,!thinking);enabled(prev,idx>0);enabled(rewind,idx>0);enabled(next,idx<len);
        for(int i=0;i<len;i++){
            TextView t=(TextView)steps.getChildAt(i);
            style(t,i==idx?MINT:i<idx?ACTIVE:SOFT,i==idx?DARK:i<idx?MINT:WHITE);
        }
        if(len>0)strip.post(()->strip.smoothScrollTo(Math.max(0,idx*dp(47)-dp(52)),0));
        getWindow().setFlags(auto?WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON:0,
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    private void seek(int to){
        if(path==null||to<0||to>path.length)return;
        settle();state=base.clone();
        for(int j=0;j<to;j++)Puzzle.turn(n,state,path[j]);
        idx=to;cube.set(n,state);refresh();
    }
    private void pause(){auto=false;handler.removeCallbacks(pulse);if(go!=null)refresh();}
    private void startStop(){
        if(auto){pause();return;}
        if(thinking)return;
        if(anim!=null)anim.end();
        if(path==null){calculate();return;}
        if(path.length==0){shuffle();return;}
        if(idx==path.length)seek(0);
        auto=true;refresh();advance(1);
    }
    private void advance(int direction){
        if(anim!=null||path==null||free)return;
        if(idx+direction<0||idx+direction>path.length){pause();return;}
        int m=direction>0?path[idx]:Puzzle.inverse(path[idx-1]);
        animate(m,direction);
    }
    private void spin(int k){
        if(!free)return;
        if(anim!=null)anim.end();
        forget();animate(face*3+k,0);
    }
    private void animate(int move,int delta){
        anim=ValueAnimator.ofFloat(0f,1f);
        anim.setDuration((long)((delta==0?410:duration[pace])*(move%3==1?1.45:1)));
        anim.setInterpolator(new AccelerateDecelerateInterpolator());
        anim.addUpdateListener(a->cube.pose(move,(float)a.getAnimatedValue()));
        anim.addListener(new AnimatorListenerAdapter(){
            @Override public void onAnimationEnd(Animator a){
                Puzzle.turn(n,state,move);idx+=delta;cube.set(n,state);anim=null;
                if(path!=null&&idx==path.length)auto=false;
                refresh();if(auto)handler.postDelayed(pulse,duration[pace]/3);
            }
        });
        anim.start();
    }
    @Override protected void onPause(){pause();if(anim!=null)anim.end();super.onPause();}
    @Override protected void onDestroy(){serial++;handler.removeCallbacksAndMessages(null);super.onDestroy();}
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);
        b.putInt("n",n);b.putByteArray("s",state);b.putByteArray("b",base);
        b.putInt("i",idx);b.putIntArray("p",path);b.putInt("f",face);b.putBoolean("free",free);
        b.putInt("pace",pace);b.putFloat("yaw",cube.yaw());b.putFloat("pitch",cube.pitch());
    }
}
