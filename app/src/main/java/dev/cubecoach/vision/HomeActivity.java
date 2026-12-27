package dev.cubecoach.vision;

import android.animation.*;
import android.os.*;
import android.app.AlertDialog;
import android.content.Intent;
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
    private LinearLayout keypad,steps;
    private HorizontalScrollView strip;
    private TextView two,three,go,prev,next,keys,speed,headline,count,rewind,note,track;
    private final TextView[] faces=new TextView[6];
    private byte[] state,base;
    private int[] path;
    private int n=3,idx,serial,face=1,pace=1;
    private boolean expanded,thinking,auto,failed;
    // Manual history is only used for undo and redo. It never enters Puzzle.solve.
    private final int[] history=new int[100];
    private int cursor,historySize;
    private final int[] duration={1080,610,296};
    private final String[] speedName={"慢速","常速","快速"};
    private ValueAnimator anim;
    private final Runnable pulse=()->{if(auto&&anim==null)advance(1);};

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        if(saved!=null){
            n=saved.getInt("n",3);state=saved.getByteArray("s");base=saved.getByteArray("b");
            idx=saved.getInt("i");path=saved.getIntArray("p");face=saved.getInt("f",1);
            expanded=saved.getBoolean("keys");pace=saved.getInt("pace",1);
            int[] h=saved.getIntArray("history");
            if(h!=null){
                historySize=h.length;cursor=saved.getInt("cursor");
                System.arraycopy(h,0,history,0,historySize);
            }
        }
        if(state==null)state=Puzzle.mixed(n,rng);
        build();
        if(saved!=null)cube.view(saved.getFloat("yaw",.61f),saved.getFloat("pitch",.47f));
        cube.set(n,state);
        if(path!=null)fillSteps();
        else if(saved==null||saved.getBoolean("thinking"))calculate();
        refresh();
    }
    private void build(){
        boolean wide=getResources().getConfiguration().orientation==2;
        boolean compact=getResources().getConfiguration().screenHeightDp<(wide?390:650);
        LinearLayout root=root();
        LinearLayout header=add(root,box(true),-1,compact?45:55,0,0);
        header.setPadding(dp(14),0,dp(14),0);
        ImageView logo=add(header,new ImageView(this),28,28,0,0);
        logo.setImageResource(R.drawable.mark);
        add(header,label("CubeCoach",19,WHITE,true),0,38,1,7);
        two=add(header,action("二阶",14,()->change(2)),50,34,0,5);
        three=add(header,action("三阶",14,()->change(3)),50,34,0,4);
        TextView help=add(header,action("?",16,this::help),34,34,0,7);
        help.setContentDescription("操作说明");

        LinearLayout main=add(root,box(wide),-1,0,1,0);
        LinearLayout play=add(main,box(false),wide?0:-1,wide?-1:0,1,0);
        play.setPadding(dp(12),0,dp(12),0);
        LinearLayout source=add(play,box(true),-1,compact?36:42,0,2);
        TextView camera=add(source,action("相机录入 · AR",15,()->input(true)),0,-1,1.35f,0);
        style(camera,ACTIVE,MINT);
        track=item(source,"追踪测试",14,()->{
            settle();
            startActivity(new Intent(this,TrackActivity.class));
        },6);
        track.setContentDescription("三阶追踪测试，无需求解");
        item(source,"手动填色",14,()->input(false),6);
        cube=add(play,new CubeView(this),-1,0,1,0);
        cube.allowTurn=true;
        cube.onGrip=()->{if(auto||anim!=null)settle();};
        cube.twist=this::spin;
        cube.listener=this::selectFace;
        TextView gesture=add(play,label("划外排拧层   ·   拖空白换视角   ·   点面选层",12,MUTED,false),-1,compact?22:27,0,0);
        gesture.setGravity(Gravity.CENTER);
        LinearLayout tools=add(play,box(true),-1,compact?33:37,0,2);
        item(tools,"视角复位",12,()->cube.view(.61f,.47f),0);
        keys=item(tools,"转面按键",12,()->{settle();expanded=!expanded;refresh();},5);
        item(tools,"随机打乱",12,this::shuffle,5);
        item(tools,"恢复整色",12,()->replace(Puzzle.clean(n),false),5);
        if(wide)play.setPadding(dp(10),0,dp(5),dp(8));

        LinearLayout lower=add(main,box(false),wide?0:-1,wide?-1:-2,wide?1.1f:0,0);
        lower.setPadding(dp(wide?5:12),0,dp(12),dp(compact?7:12));
        if(wide)lower.setGravity(Gravity.CENTER);
        keypad=add(lower,box(false),-1,compact?68:83,0,6);
        LinearLayout parts=add(keypad,box(true),-1,0,1,0);
        for(int k=0;k<6;k++){
            final int f=k;
            faces[k]=item(parts,Puzzle.LABEL[f]+" "+Puzzle.LETTERS.charAt(f),13,()->selectFace(f),f==0?0:4);
        }
        LinearLayout moves=add(keypad,box(true),-1,0,1,5);
        item(moves,"逆时针 90°",13,()->spin(face*3+2),0);
        item(moves,"转 180°",13,()->spin(face*3+1),5);
        item(moves,"顺时针 90°",13,()->spin(face*3),5);

        LinearLayout player=add(lower,box(false),-1,compact?134:161,0,compact?6:9);
        int inset=compact?8:12;
        player.setPadding(dp(inset),dp(inset-3),dp(inset),dp(inset));
        player.setBackground(shape(PANEL,18));
        LinearLayout line=add(player,box(true),-1,compact?31:36,0,0);
        headline=add(line,label("",17,WHITE,true),0,-1,1,0);
        count=add(line,label("",12,MINT,true),59,-1,0,3);count.setGravity(Gravity.CENTER);
        speed=add(line,action(speedName[pace],12,()->{pace=(pace+1)%3;speed.setText(speedName[pace]);}),45,-1,0,4);
        speed.setContentDescription("切换播放速度");
        LinearLayout timeline=add(player,box(true),-1,0,1,compact?5:8);
        rewind=add(timeline,action("起点",12,()->seek(0)),42,-1,0,0);
        strip=add(timeline,new HorizontalScrollView(this),0,-1,1,5);
        strip.setHorizontalScrollBarEnabled(false);
        steps=box(true);strip.addView(steps,new FrameLayout.LayoutParams(-2,-1));
        note=add(timeline,label("",13,MUTED,false),0,-1,1,0);
        LinearLayout actions=add(player,box(true),-1,compact?39:46,0,compact?7:9);
        prev=item(actions,"上一步",14,()->arrow(-1),0);
        go=add(actions,action("自动还原",16,this::startStop),0,-1,1.7f,6);
        next=item(actions,"下一步",14,()->arrow(1),6);
        selected(go,true);
    }
    private void help(){
        settle();
        new AlertDialog.Builder(this).setTitle("操作说明")
            .setMessage("点「相机录入 · AR」后用后置镜头扫齐六面，跟着箭头一步一步转。转好后稍停，看到剩余步数减少再继续。可随时切换到 3D 步骤。也可以手动填色。没有实物也可以直接在立体魔方上操作。\n\n沿最外排划动拧层，拖动空白处换视角。点一个面或「转面按键」可以用按钮拧六个面。视角复位只调整观察方向，恢复整色会重置整个局面。\n\n拧动后可撤销、重做或计算还原。播放时按住魔方会停在当前步结束的位置。手动拧动会清除旧解法。点步骤符号可跳到那一步之前，点「起点」返回本条解法的初始局面。\n\nU、R、F、D、L、B 依次是初始视角的上、右、前、下、左、后。正对该面看，单个字母表示顺时针 90°，带 ′ 表示逆时针，带 2 表示 180°。")
            .setPositiveButton("知道了",null).show();
    }
    private void input(boolean camera){
        settle();
        startActivityForResult(new Intent(this,InputActivity.class)
                .putExtra("n",n).putExtra("cube",state).putExtra("camera",camera),11);
    }
    @Override protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);
        if(req==11&&result==RESULT_OK&&data!=null){
            byte[] s=data.getByteArrayExtra("cube");if(s==null||Puzzle.check(n,s)!=0)return;
            int[] route=data.getIntArrayExtra("route");
            // A deliberate change to 3D playback must keep the chosen route.
            if(route!=null){
                byte[] end=s.clone();
                for(int m:route)Puzzle.turn(n,end,m);
                if(Puzzle.complete(n,end)){
                    replace(s,false);base=s.clone();path=route;idx=0;
                    fillSteps();refresh();return;
                }
            }
            replace(s,true);
        }
    }
    // All state replacements are performed between completed turns.
    private void forget(){
        auto=false;handler.removeCallbacks(pulse);
        serial++;idx=0;path=null;base=null;thinking=failed=false;steps.removeAllViews();
    }
    private void settle(){
        auto=false;handler.removeCallbacks(pulse);
        if(anim!=null)anim.end();
        refresh();
    }
    private void change(int order){
        if(order==n)return;
        settle();n=order;
        replace(Puzzle.mixed(n,rng),true);
    }
    private void shuffle(){replace(Puzzle.mixed(n,rng),true);}
    private void replace(byte[] nextState,boolean compute){
        settle();forget();state=nextState;cursor=historySize=0;expanded=false;
        cube.set(n,state);cube.view(.61f,.47f);
        if(compute)calculate();else refresh();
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
                base=sample;path=answer;idx=0;cursor=historySize=0;fillSteps();refresh();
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
    }
    private void refresh(){
        selected(two,n==2);selected(three,n==3);
        track.setVisibility(n==3?View.VISIBLE:View.GONE);
        keypad.setVisibility(expanded?View.VISIBLE:View.GONE);
        keys.setText(expanded?"收起按键":"转面按键");
        style(keys,expanded?ACTIVE:SOFT,expanded?MINT:WHITE);
        if(expanded)for(int i=0;i<6;i++)style(faces[i],i==face?Puzzle.INK[i]:SOFT,i==face?BG:WHITE);
        int len=path==null?0:path.length;
        boolean route=len>0;
        boolean done=route?idx==len:anim==null&&Puzzle.complete(n,state);
        int m=idx<len?path[idx]:-1;
        cube.highlight(expanded?face:m>=0?m/3:-1);
        headline.setText(thinking?"正在计算六面…":failed?"暂时无法求解":done?"六面已还原":
                m>=0?Puzzle.LABEL[m/3]+"面  "+Puzzle.action(m):"手动转动");
        headline.setTextColor(done?MINT:WHITE);
        count.setVisibility(route?View.VISIBLE:View.GONE);
        count.setText(idx+" / "+len+" 步");
        speed.setVisibility(route?View.VISIBLE:View.GONE);
        rewind.setVisibility(route?View.VISIBLE:View.GONE);
        strip.setVisibility(route?View.VISIBLE:View.GONE);
        note.setVisibility(route?View.GONE:View.VISIBLE);
        if(!route){
            note.setText(thinking?"首次生成搜索表，请稍等":failed?"请核对已录入的颜色":
                    done?"可以自己拧几步，或点「随机打乱」":
                    cursor==0?"继续拧层，或计算当前局面的解法":
                    "最近转动    "+historyText());
        }
        go.setText(thinking?"计算中":failed?"重新计算":auto?"暂停":done?(route?"重新播放":"已还原"):
                !route?"计算还原":idx==0?"自动还原":"继续还原");
        prev.setText(route?"上一步":"撤销");next.setText(route?"下一步":"重做");
        enabled(go,!thinking&&(route||!done));
        enabled(prev,route?idx>0:cursor>0);enabled(rewind,idx>0);enabled(next,route?idx<len:cursor<historySize);
        for(int i=0;i<len;i++){
            TextView t=(TextView)steps.getChildAt(i);
            style(t,i==idx?MINT:i<idx?ACTIVE:SOFT,i==idx?DARK:i<idx?MINT:WHITE);
        }
        if(route)strip.post(()->strip.smoothScrollTo(Math.max(0,idx*dp(47)-dp(46)),0));
        getWindow().setFlags(auto?WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON:0,
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    private String historyText(){
        StringBuilder b=new StringBuilder();
        for(int i=Math.max(0,cursor-7);i<cursor;i++)b.append(Puzzle.code(history[i])).append("  ");
        return b.toString();
    }
    private void seek(int to){
        if(path==null||to<0||to>path.length)return;
        settle();expanded=false;state=base.clone();
        for(int j=0;j<to;j++)Puzzle.turn(n,state,path[j]);
        idx=to;cube.set(n,state);refresh();
    }
    private void startStop(){
        boolean playing=auto;
        settle();
        if(playing||thinking)return;
        expanded=false;
        if(path==null||path.length==0){
            if(!Puzzle.complete(n,state))calculate();else refresh();
            return;
        }
        if(idx==path.length)seek(0);
        auto=true;refresh();advance(1);
    }
    private void arrow(int direction){
        settle();
        if(path!=null&&path.length>0){expanded=false;advance(direction);return;}
        if(cursor+direction<0||cursor+direction>historySize)return;
        forget();
        int move=direction>0?history[cursor++]:Puzzle.inverse(history[--cursor]);
        face=move/3;animate(move,0);
    }
    private void advance(int direction){
        if(anim!=null||path==null)return;
        if(idx+direction<0||idx+direction>path.length){settle();return;}
        int m=direction>0?path[idx]:Puzzle.inverse(path[idx-1]);
        animate(m,direction);
    }
    private void selectFace(int f){
        settle();expanded=true;face=f;refresh();
    }
    private void spin(int move){
        settle();forget();face=move/3;
        if(cursor==history.length){
            System.arraycopy(history,1,history,0,history.length-1);
            cursor--;
        }
        history[cursor++]=move;historySize=cursor;
        animate(move,0);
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
        refresh();anim.start();
    }
    @Override protected void onPause(){settle();super.onPause();}
    @Override protected void onDestroy(){serial++;handler.removeCallbacksAndMessages(null);super.onDestroy();}
    @Override protected void onSaveInstanceState(Bundle b){
        settle();
        super.onSaveInstanceState(b);
        b.putInt("n",n);b.putByteArray("s",state);b.putByteArray("b",base);
        b.putInt("i",idx);b.putIntArray("p",path);b.putInt("f",face);b.putBoolean("keys",expanded);
        b.putInt("pace",pace);b.putFloat("yaw",cube.yaw());b.putFloat("pitch",cube.pitch());
        b.putBoolean("thinking",thinking);b.putIntArray("history",Arrays.copyOf(history,historySize));b.putInt("cursor",cursor);
    }
}
