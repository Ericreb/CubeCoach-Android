package dev.cubecoach.vision;

import android.app.Dialog;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** One corner at a time. A color conflict never gets a twist animation. */
final class CornerDoctor {
    interface Result { void apply(byte[] corrected); }
    interface Review { void open(int face, int pos); }

    private static final int AMBER=0xffffcb78;
    // LiveCube presents FACES[c][0] on top, [1] on the right, [2] at front.
    private static final int[] SLOT={0,2,1};
    private static final String[] SIDE={"上","前","右"};
    private final Ui host;
    private final CornerMath report;
    private final Result result;
    private final Review review;
    private final Dialog dialog;
    private final LinearLayout body;
    private final int[] conflicts=new int[8];
    private final boolean twist,wide;
    private int total,index;
    private TextView page,instruction,reason,holding;
    private LinearLayout cells;
    private LiveCube cube;

    static void show(Ui host,int n,byte[] state,Result callback){
        show(host,n,state,callback,null);
    }
    static void show(Ui host,int n,byte[] state,Result callback,Review review){
        if((n!=2&&n!=3)||state==null||state.length!=6*n*n){
            host.say("请先录入六面颜色。");return;
        }
        new CornerDoctor(host,new CornerMath(n,state),callback,review).open();
    }

    private CornerDoctor(Ui host,CornerMath report,Result result,Review review){
        this.host=host;this.report=report;this.result=result;this.review=review;
        twist=!report.options.isEmpty();
        // Start with the easiest issues to see, especially two identical stickers.
        if(twist)total=report.options.size();
        else for(CornerMath.Status kind:new CornerMath.Status[]{
                CornerMath.Status.REPEATED_COLOR,CornerMath.Status.OPPOSITE,
                CornerMath.Status.MIRRORED,CornerMath.Status.DUPLICATE}){
            for(int i=0;i<8;i++)if(report.status[i]==kind)conflicts[total++]=i;
        }
        Configuration cfg=host.getResources().getConfiguration();
        wide=cfg.screenWidthDp>=580&&cfg.screenHeightDp<510;
        dialog=new Dialog(host,android.R.style.Theme_Material_Dialog_NoActionBar);
        ScrollView scroll=new ScrollView(host);
        body=host.box(false);
        int pad=host.dp(wide?12:16);
        body.setPadding(pad,host.dp(12),pad,pad);
        body.setBackground(host.shape(Ui.PANEL,20));
        scroll.addView(body);
        dialog.setContentView(scroll);
        dialog.setOnDismissListener(d->{if(cube!=null)cube.release();});
        dialog.setCanceledOnTouchOutside(true);
    }

    private void open(){
        if(report.error==1||total==0)summary();
        else focus();
        Window window=dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        int width=host.getResources().getConfiguration().screenWidthDp;
        int max=wide&&cube!=null?720:420;
        window.setLayout(host.dp(Math.min(max,width-22)),-2);
        dialog.show();
    }

    private TextView paragraph(LinearLayout box,String text,int size,int color,boolean bold,int gap){
        TextView p=host.add(box,new TextView(host),-1,-2,0,gap);
        p.setTextSize(size);p.setTextColor(color);p.setText(text);
        p.setLineSpacing(host.dp(1),1);
        if(bold)p.setTypeface(Typeface.DEFAULT_BOLD);
        return p;
    }

    private void jump(int absolute){
        dialog.dismiss();
        int area=report.n*report.n;
        if(review!=null)review.open(absolute/area,absolute%area);
    }

    private void summary(){
        int err=report.error,missing=-1;
        String title,detail;
        if(err==0){
            title="八角检查通过";
            detail=Puzzle.complete(report.n,report.state)?"六面已经还原。":
                "录入的八个角都符合规则。返回后点「校验并求解」即可查看还原步骤。";
        }else if(err==1){
            int left=0;
            for(int i=0;i<report.state.length;i++)if(report.state[i]<0||report.state[i]>=6){
                if(missing<0)missing=i;
                left++;
            }
            title="还有 "+left+" 格待录入";
            detail="先补齐六面的颜色，再检查角块。";
        }else if(err==5){
            title="仅扭转一个角无法还原";
            detail="还需核对其他色块，先不要动实物。"+
                (report.followingError==0?"请复核六面颜色和朝向。":Puzzle.error(report.followingError));
        }else if(err==2){
            title="颜色数量不符";
            int[] counts=new int[6];
            for(byte value:report.state)if(value>=0&&value<6)counts[value]++;
            int target=report.n*report.n;
            StringBuilder msg=new StringBuilder("每种颜色应有 "+target+" 格。请复核");
            for(int i=0,j=0;i<6;i++)if(counts[i]!=target){
                if(j++!=0)msg.append("、");
                msg.append(Puzzle.COLORS[i]).append("色 ").append(counts[i]).append(" 格");
            }
            detail=msg.append("。").toString();
        }else{
            title=err>=6&&err<=8?"角块正常，请核对棱块":"请核对六面录入";
            detail=Puzzle.error(err);
        }
        paragraph(body,title,19,err==0?Ui.MINT:AMBER,true,3);
        paragraph(body,detail,14,Ui.WHITE,false,10);
        LinearLayout row=host.add(body,host.box(true),-1,44,0,15);
        TextView close=host.item(row,"返回录入",14,dialog::dismiss,0);
        if(missing>=0&&review!=null){
            final int pos=missing;
            host.selected(host.item(row,"去补色",14,()->jump(pos),6),true);
        }else host.selected(close,true);
    }

    private void focus(){
        LinearLayout head=host.add(body,host.box(true),-1,36,0,0);
        host.add(head,host.label(twist?"单角修正演示":"核对亮起的角",19,Ui.WHITE,true),0,35,1,0);
        page=host.add(head,host.label("",13,twist?Ui.MINT:AMBER,true),72,32,0,3);
        page.setGravity(Gravity.CENTER);
        host.add(head,host.action("返回",13,dialog::dismiss),49,34,0,5);
        LinearLayout main=host.add(body,host.box(wide),-1,-2,0,9);
        LinearLayout visual=host.add(main,host.box(false),wide?0:-1,-2,wide?1:0,0);
        visual.setBackground(host.shape(Ui.BG,15));
        int screenH=host.getResources().getConfiguration().screenHeightDp;
        int height=wide?Math.max(145,Math.min(216,screenH-155)):
            Math.max(160,Math.min(260,screenH-400));
        cube=host.add(visual,new LiveCube(host),-1,height,0,0);
        holding=host.add(visual,host.label("",14,Ui.WHITE,true),-1,33,0,0);
        holding.setGravity(Gravity.CENTER);
        holding.setPadding(host.dp(6),0,host.dp(6),host.dp(4));
        LinearLayout controls=host.add(main,host.box(false),wide?0:-1,-2,wide?1.18f:0,wide?12:0);
        instruction=paragraph(controls,"",16,twist?Ui.MINT:AMBER,true,wide?0:10);
        reason=paragraph(controls,"",13,Ui.WHITE,false,4);
        cells=host.add(controls,host.box(true),-1,62,0,10);
        if(twist){
            paragraph(controls,"仅模拟一个可行方案，无法断定原来扭了哪个角。请勿硬拧实物。",12,Ui.MUTED,false,8);
            cube.setOnClickListener(v->cube.replay());
        }else{
            paragraph(controls,review==null?"返回录入页核对这三个格子。":"点上方任一色块，回到对应格子核对或重扫。",13,Ui.MUTED,false,7);
        }
        LinearLayout actions=host.add(controls,host.box(true),-1,44,0,10);
        if(twist){
            if(total>1)host.item(actions,"换个角",14,()->select(index+1),0);
            host.item(actions,"再看一次",14,cube::replay,total>1?6:0);
            TextView preview=host.add(actions,host.action("预览修正",14,()->{
                byte[] corrected=report.options.get(index).corrected.clone();
                dialog.dismiss();result.apply(corrected);
            }),0,-1,1.25f,6);
            host.selected(preview,true);
        }else if(total>1){
            host.item(actions,"上一处",14,()->select(index-1),0);
            host.selected(host.item(actions,"下一处",14,()->select(index+1),7),true);
        }else{
            host.selected(host.item(actions,"返回核对",14,dialog::dismiss,0),true);
        }
        select(0);
    }

    private void select(int cursor){
        index=(cursor+total)%total;
        CornerMath.Option option=twist?report.options.get(index):null;
        int c=twist?option.corner:conflicts[index];
        int[] faces=CornerMath.FACES[c];
        page.setText((twist?"方案 ":"待查 ")+(index+1)+" / "+total);
        holding.setText(report.n==3?Puzzle.COLORS[faces[0]]+"心朝上    "+Puzzle.COLORS[faces[2]]+
            "心朝前    "+Puzzle.COLORS[faces[1]]+"心朝右":"对照没亮起的格子，按图摆放魔方");
        if(twist){
            String direction=option.clockwise?"顺时针":"逆时针";
            instruction.setText("从亮角朝中心看，"+direction+" 120°");
            reason.setText(option.solved?"这个角转完，六面就能直接复原。":"看亮角三格的变化。下方显示转动前后的颜色。");
        }else describeConflict(c);
        cells.removeAllViews();
        for(int i=0;i<3;i++){
            final int absolute=report.cells[c][SLOT[i]];
            int before=report.state[absolute];
            LinearLayout column=host.add(cells,host.box(false),0,-1,1,i==0?0:6);
            TextView name=host.add(column,host.label(SIDE[i]+"面",12,Ui.MUTED,false),-1,19,0,0);
            name.setGravity(Gravity.CENTER);
            if(twist){
                LinearLayout move=host.add(column,host.box(true),-1,39,0,3);
                swatch(move,before);
                TextView arrow=host.add(move,host.label("→",14,Ui.MUTED,true),16,-1,0,0);
                arrow.setGravity(Gravity.CENTER);
                swatch(move,option.corrected[absolute]);
            }else{
                TextView b=host.add(column,host.action(Puzzle.COLORS[before],15,()->jump(absolute)),-1,40,0,3);
                host.style(b,Puzzle.INK[before],Ui.BG);
                b.setContentDescription("核对图中"+SIDE[i]+"面的"+Puzzle.COLORS[before]+"色格");
                if(review==null)b.setClickable(false);
            }
        }
        cube.corner(report.n,report.state,c,twist?(option.clockwise?1:-1):0);
    }

    private void swatch(LinearLayout row,int color){
        TextView t=host.add(row,host.label(Puzzle.COLORS[color],14,Ui.BG,true),0,-1,1,0);
        host.style(t,Puzzle.INK[color],Ui.BG);
        t.setGravity(Gravity.CENTER);
    }

    private void describeConflict(int c){
        int[] p=report.cells[c];
        int a=report.state[p[0]],b=report.state[p[1]],d=report.state[p[2]];
        String why;
        switch(report.status[c]){
            case REPEATED_COLOR:
                why="同一个角里出现了两格"+Puzzle.COLORS[a==b||a==d?a:b]+"色";break;
            case OPPOSITE:
                int x=a%3==b%3||a%3==d%3?a:b,y=x%3==d%3?d:b;
                why=Puzzle.COLORS[x]+"色和"+Puzzle.COLORS[y]+"色不能在同一个角";break;
            case MIRRORED:
                why="这三种颜色在角上的顺序反了";break;
            default:
                why="这个角的配色在别处也出现了";
        }
        instruction.setText(why);
        reason.setText("扭角无法修正这种组合。先检查颜色和拍摄朝向。");
    }
}
