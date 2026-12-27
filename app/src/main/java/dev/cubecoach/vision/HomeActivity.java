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

/** Virtual workbench and step viewer share CubeView and the original solver. */
public final class HomeActivity extends Ui {
    private static final ExecutorService POOL=Executors.newSingleThreadExecutor();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Random rng=new Random();
    private CubeView cube;
    private LinearLayout toolbar,steps,player,tools,primary;
    private HorizontalScrollView strip;
    private TextView two,three,go,prev,next,speed,headline,count,rewind,note;
    private TextView title,more,undo,redo,solve,hint,context;
    private byte[] state,base,older,newer;
    private int[] path;
    private int n=3,idx,serial,pace=1;
    private boolean inPlayer,preview,thinking,auto,failed,startAfterSolve;
    private Bundle alternate;
    private final int[] history=new int[100];
    private int cursor,historySize;
    private final int[] duration={1080,610,296};
    private final String[] speedName={"慢速","常速","快速"};
    private ValueAnimator anim;
    private final Runnable pulse=()->{if(auto&&anim==null)advance(1);};

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        preview=getIntent().getBooleanExtra("preview",false);
        if(saved==null&&!preview)saved=getIntent().getBundleExtra("workspace");
        n=getIntent().getIntExtra("n",3)==2?2:3;
        if(saved!=null){
            alternate=saved.getBundle("other");
            n=saved.getInt("n",n);inPlayer=saved.getBoolean("playing");
            state=saved.getByteArray("s");base=saved.getByteArray("b");
            path=saved.getIntArray("p");idx=saved.getInt("i");pace=saved.getInt("pace",1);
            loadHistory(saved);
        }else if(preview){
            inPlayer=true;
            state=getIntent().getByteArrayExtra("cube");
            if(state==null||state.length!=6*n*n||Puzzle.check(n,state)!=0){finish();return;}
            path=verifiedPath(state,getIntent().getIntArrayExtra("route"));
            if(path!=null)base=state.clone();
        }
        if(state==null)state=Puzzle.mixed(n,rng);
        build();
        if(saved!=null)cube.view(saved.getFloat("yaw",.61f),saved.getFloat("pitch",.47f));
        cube.set(n,state);
        if(path!=null)fillSteps();
        else if(inPlayer&&!Puzzle.complete(n,state))calculate();
        refresh();
    }
    private int[] verifiedPath(byte[] s,int[] moves){
        if(moves==null)return null;
        byte[] end=s.clone();
        for(int m:moves){
            if(m<0||m>=18)return null;
            Puzzle.turn(n,end,m);
        }
        return Puzzle.complete(n,end)?moves:null;
    }
    private void build(){
        boolean wide=getResources().getConfiguration().orientation==2;
        boolean compact=getResources().getConfiguration().screenHeightDp<(wide?410:660);
        LinearLayout root=root();
        toolbar=add(root,box(true),-1,compact?46:60,0,0);
        toolbar.setPadding(dp(12),0,dp(12),0);
        add(toolbar,iconButton("back","返回",this::onBackPressed),44,44,0,0);
        title=add(toolbar,label("",18,WHITE,true),0,-1,1,0);
        title.setGravity(Gravity.CENTER);
        more=add(toolbar,iconButton("more","魔方工具",this::menu),44,44,0,0);
        LinearLayout body=add(root,box(wide),-1,0,1,0);
        body.setPadding(dp(wide?10:19),dp(compact?1:6),dp(wide?14:19),dp(compact?12:25));
        LinearLayout left=add(body,box(false),wide?0:-1,wide?-1:0,1,0);
        LinearLayout controls=wide?add(body,box(false),0,-1,1,10):left;
        if(wide)controls.setGravity(Gravity.CENTER);
        tools=add(wide?controls:left,box(true),-1,44,0,0);
        LinearLayout orders=add(tools,box(true),136,43,0,0);
        orders.setBackground(shape(PANEL,14));orders.setPadding(dp(3),dp(3),dp(3),dp(3));
        two=item(orders,"二阶",14,()->change(2),0);
        three=item(orders,"三阶",14,()->change(3),3);
        add(tools,new View(this),0,-1,1,0);
        undo=add(tools,iconButton("undo","撤销",()->undoRedo(-1)),42,42,0,0);
        redo=add(tools,iconButton("redo","重做",()->undoRedo(1)),42,42,0,0);
        context=add(wide?controls:left,label("",13,MUTED,false),-1,compact?25:31,0,0);
        context.setGravity(Gravity.CENTER);
        cube=add(left,new CubeView(this),-1,0,1,0);
        cube.onGrip=()->{if(auto||anim!=null)settle();};
        cube.twist=this::spin;
        hint=add(controls,label("",13,MUTED,false),-1,compact?31:39,0,wide?14:0);
        hint.setGravity(Gravity.CENTER);
        primary=add(controls,box(true),-1,compact?48:57,0,compact?8:13);
        TextView shuffle=add(primary,action("打乱",16,this::shuffle),0,-1,1,0);
        shuffle.setBackground(shape(SOFT,17));
        decorate(shuffle,"shuffle",WHITE);
        solve=add(primary,action("自动还原",16,this::solveAndPlay),0,-1,1.57f,10);
        accent(solve);decorate(solve,"play",DARK);
        player=add(controls,box(false),-1,compact?157:185,0,wide?8:2);
        int inset=compact?10:14;
        player.setPadding(dp(inset),dp(inset-3),dp(inset),dp(inset));
        player.setBackground(shape(PANEL,20));
        LinearLayout line=add(player,box(true),-1,compact?33:38,0,0);
        headline=add(line,label("",16,WHITE,true),0,-1,1,0);
        count=add(line,label("",13,MINT,true),66,-1,0,3);count.setGravity(Gravity.CENTER);
        speed=add(line,action(speedName[pace],13,()->{pace=(pace+1)%3;speed.setText(speedName[pace]);}),51,-1,0,5);
        speed.setContentDescription("切换播放速度");
        LinearLayout timeline=add(player,box(true),-1,0,1,compact?7:11);
        rewind=add(timeline,action("起点",12,()->seek(0)),42,-1,0,0);
        strip=add(timeline,new HorizontalScrollView(this),0,-1,1,5);
        strip.setHorizontalScrollBarEnabled(false);
        steps=box(true);strip.addView(steps,new FrameLayout.LayoutParams(-2,-1));
        note=add(timeline,label("",13,MUTED,false),0,-1,1,0);
        LinearLayout actions=add(player,box(true),-1,compact?44:52,0,compact?7:12);
        prev=add(actions,iconButton("prev","上一步",()->arrow(-1)),0,-1,1,0);
        go=add(actions,action("播放",16,this::startStop),0,-1,1.5f,9);
        next=add(actions,iconButton("next","下一步",()->arrow(1)),0,-1,1,9);
        prev.setBackground(shape(SOFT,15));next.setBackground(shape(SOFT,15));accent(go);
    }
    private void decorate(TextView v,String glyph,int tint){
        v.setPadding(dp(14),0,dp(14),0);
        v.setCompoundDrawablePadding(dp(4));
        v.setCompoundDrawablesWithIntrinsicBounds(new Glyph(glyph,tint,dp(18)),null,null,null);
    }
    private void menu(){
        if(inPlayer){cube.view(.61f,.47f);return;}
        settle();
        showMenu("魔方工具",new String[]{"手动填色","视角复位","恢复六面整色"},new Runnable[]{
            ()->startActivityForResult(new Intent(this,InputActivity.class).putExtra("n",n)
                .putExtra("cube",state).putExtra("camera",false).putExtra("fromAR",false),11),
            ()->cube.view(.61f,.47f),
            ()->new AlertDialog.Builder(this).setTitle("恢复六面整色？")
                .setMessage("当前魔方会回到初始配色。可用撤销恢复。").setNegativeButton("取消",null)
                .setPositiveButton("恢复整色",(dialog,id)->replace(Puzzle.clean(n))).show()
        });
    }
    @Override protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);
        if(req!=11||result!=RESULT_OK||data==null)return;
        byte[] s=data.getByteArrayExtra("cube");
        int order=data.getIntExtra("n",n);
        if((order!=2&&order!=3)||s==null||s.length!=6*order*order||Puzzle.check(order,s)!=0)return;
        if(order!=n)change(order);
        replace(s);
        int[] route=verifiedPath(s,data.getIntArrayExtra("route"));
        if(Puzzle.complete(n,s)){say("已是整色");return;}
        inPlayer=true;
        if(route!=null){
            base=s.clone();path=route;idx=0;fillSteps();refresh();
        }else calculate();
    }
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
        if(order==n||inPlayer)return;
        settle();Bundle old=workspace();forget();
        Bundle target=alternate;alternate=old;n=order;
        if(target!=null&&target.getInt("n")==order){
            state=target.getByteArray("s");loadHistory(target);
            cube.view(target.getFloat("yaw",.61f),target.getFloat("pitch",.47f));
        }else{
            cursor=historySize=0;older=newer=null;state=Puzzle.mixed(n,rng);
            cube.view(.61f,.47f);
        }
        cube.set(n,state);refresh();
    }
    private void shuffle(){replace(Puzzle.mixed(n,rng));}
    private void replace(byte[] nextState){
        settle();forget();older=state.clone();newer=null;cursor=historySize=0;
        state=nextState;cube.set(n,state);cube.view(.61f,.47f);refresh();
    }
    private void undoRedo(int direction){
        settle();
        if((direction<0&&cursor>0)||(direction>0&&newer==null&&cursor<historySize)){arrow(direction);return;}
        if(direction<0&&older!=null){newer=state;state=older;older=null;}
        else if(direction>0&&newer!=null){older=state;state=newer;newer=null;}
        else return;
        forget();cube.set(n,state);refresh();
    }
    private void solveAndPlay(){
        if(inPlayer)return;
        settle();if(Puzzle.complete(n,state))return;
        inPlayer=true;startAfterSolve=true;
        calculate();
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
                    startAfterSolve=false;failed=true;say(Puzzle.error(answer==null?9:-answer[0]));refresh();return;
                }
                base=sample;path=answer;idx=0;fillSteps();refresh();
                if(startAfterSolve&&path.length>0&&inPlayer&&!isFinishing()){
                    startAfterSolve=false;startStop();
                }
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
        if(cube==null)return;
        title.setText(inPlayer?"3D 还原":"虚拟魔方");
        more.setContentDescription(inPlayer?"视角复位":"魔方工具");
        more.setForeground(new Glyph(inPlayer?"reset":"more",WHITE,dp(22)));
        tools.setVisibility(inPlayer?View.GONE:View.VISIBLE);
        context.setVisibility(inPlayer?View.VISIBLE:View.GONE);
        context.setText((n==2?"二阶":"三阶")+(preview?" · 预览不改变实物进度":" · 拖动魔方可换视角"));
        hint.setVisibility(inPlayer?View.GONE:View.VISIBLE);
        primary.setVisibility(inPlayer?View.GONE:View.VISIBLE);
        player.setVisibility(inPlayer?View.VISIBLE:View.GONE);
        selected(two,n==2);selected(three,n==3);
        cube.allowTurn=!inPlayer;
        cube.setContentDescription(inPlayer?"三维还原演示，拖动切换视角":"沿外排滑动拧层，拖动空白处切换视角");
        int len=path==null?0:path.length;
        boolean route=len>0;
        boolean done=route?idx==len:anim==null&&Puzzle.complete(n,state);
        int m=idx<len?path[idx]:-1;
        cube.highlight(inPlayer&&m>=0?m/3:-1);
        boolean canUndo=cursor>0||older!=null,canRedo=cursor<historySize||newer!=null;
        undo.setVisibility(canUndo||canRedo?View.VISIBLE:View.GONE);redo.setVisibility(undo.getVisibility());
        enabled(undo,canUndo);enabled(redo,canRedo);enabled(solve,!done&&!thinking);
        hint.setText((done?"已还原  ·  ":"")+"划外排拧层  ·  拖空白换视角");
        headline.setText(thinking?"正在计算解法…":failed?"暂时无法求解":done?"六面已还原":
                m>=0?Puzzle.LABEL[m/3]+"面  "+Puzzle.action(m):"等待计算");
        headline.setTextColor(done?MINT:WHITE);
        count.setVisibility(route?View.VISIBLE:View.GONE);
        count.setText(idx+" / "+len+" 步");
        speed.setVisibility(route?View.VISIBLE:View.GONE);
        rewind.setVisibility(route?View.VISIBLE:View.GONE);
        strip.setVisibility(route?View.VISIBLE:View.GONE);
        note.setVisibility(route?View.GONE:View.VISIBLE);
        if(!route)note.setText(thinking?"首次计算可能需要几秒":failed?"请返回核对颜色，或重新计算":
                    done?"魔方已经还原":"点击播放开始计算");
        go.setText(thinking?"计算中":failed?"重新计算":auto?"暂停":done?(route?"重播":"已还原"):"播放");
        enabled(go,!thinking&&(route||!done));
        enabled(prev,idx>0);enabled(rewind,idx>0);enabled(next,idx<len);
        for(int i=0;i<len;i++){
            TextView t=(TextView)steps.getChildAt(i);
            style(t,i==idx?MINT:i<idx?ACTIVE:SOFT,i==idx?DARK:i<idx?MINT:WHITE);
        }
        if(route)strip.post(()->strip.smoothScrollTo(Math.max(0,idx*dp(47)-dp(46)),0));
        getWindow().setFlags(auto?WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON:0,
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    private void seek(int to){
        if(path==null||to<0||to>path.length)return;
        settle();state=base.clone();
        for(int j=0;j<to;j++)Puzzle.turn(n,state,path[j]);
        idx=to;cube.set(n,state);refresh();
    }
    private void startStop(){
        boolean playing=auto;
        settle();
        if(playing||thinking)return;
        if(path==null||path.length==0){
            if(!Puzzle.complete(n,state)){startAfterSolve=true;calculate();}else refresh();
            return;
        }
        if(idx==path.length)seek(0);
        auto=true;refresh();advance(1);
    }
    private void arrow(int direction){
        settle();
        if(path!=null&&path.length>0){advance(direction);return;}
        if(cursor+direction<0||cursor+direction>historySize)return;
        forget();
        int move=direction>0?history[cursor++]:Puzzle.inverse(history[--cursor]);
        animate(move,0);
    }
    private void advance(int direction){
        if(anim!=null||path==null)return;
        if(idx+direction<0||idx+direction>path.length){settle();return;}
        int m=direction>0?path[idx]:Puzzle.inverse(path[idx-1]);
        animate(m,direction);
    }
    private void spin(int move){
        settle();forget();if(newer!=null){newer=null;cursor=historySize=0;}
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
    @Override public void onBackPressed(){
        settle();startAfterSolve=false;
        if(preview){finish();return;}
        if(inPlayer){
            if(idx>0&&base!=null){
                older=base.clone();newer=null;cursor=historySize=0;
            }
            forget();inPlayer=false;refresh();return;
        }
        Bundle b=workspace();b.putBundle("other",alternate);
        setResult(RESULT_OK,new Intent().putExtra("workspace",b));finish();
    }
    @Override protected void onPause(){
        startAfterSolve=false;
        if(cube!=null)settle();
        super.onPause();
    }
    @Override protected void onDestroy(){serial++;handler.removeCallbacksAndMessages(null);super.onDestroy();}
    private void loadHistory(Bundle saved){
        int[] h=saved.getIntArray("history");
        cursor=historySize=0;
        if(h!=null){
            historySize=h.length;cursor=saved.getInt("cursor");
            System.arraycopy(h,0,history,0,historySize);
        }
        older=saved.getByteArray("older");newer=saved.getByteArray("newer");
    }
    private Bundle workspace(){
        Bundle b=new Bundle();
        b.putInt("n",n);b.putByteArray("s",state.clone());b.putByteArray("b",base);
        b.putInt("i",idx);b.putIntArray("p",path);b.putBoolean("playing",inPlayer);
        b.putInt("pace",pace);b.putFloat("yaw",cube.yaw());b.putFloat("pitch",cube.pitch());
        b.putByteArray("older",older);b.putByteArray("newer",newer);
        b.putIntArray("history",Arrays.copyOf(history,historySize));b.putInt("cursor",cursor);
        return b;
    }
    @Override protected void onSaveInstanceState(Bundle b){
        if(cube!=null){settle();b.putAll(workspace());b.putBundle("other",alternate);}
        super.onSaveInstanceState(b);
    }
}
