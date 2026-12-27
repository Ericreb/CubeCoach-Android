package dev.cubecoach.vision;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.widget.*;
import java.util.*;

final class OrientationChoice {
    interface Take {void apply(byte[] state);}
    private final Ui host;
    private final int n;
    private final byte[] raw;
    private final List<byte[]> options=new ArrayList<>();
    private final int legal;
    private int page,face;
    private final Dialog dialog;
    private final TextView label,note;
    private final LiveCube cube;

    OrientationChoice(Ui context,int n,byte[] src,FaceAlignment choices,Take accept){
        host=context;this.n=n;raw=src;legal=choices.legal.size();
        options.addAll(choices.legal);options.addAll(choices.twisted);
        dialog=new Dialog(host,android.R.style.Theme_Material_Dialog_NoActionBar);
        ScrollView scroll=new ScrollView(host);
        LinearLayout root=host.box(false);root.setPadding(host.dp(14),host.dp(14),host.dp(14),host.dp(14));
        root.setBackground(host.shape(Ui.PANEL,21));scroll.addView(root);
        label=host.add(root,host.label("",18,Ui.MINT,true),-1,35,0,0);
        TextView tip=host.add(root,new TextView(host),-1,-2,0,5);
        tip.setTextColor(Ui.WHITE);tip.setTextSize(14);
        tip.setText("同样的照片能拼出多种局面。只翻整颗，对照实物核对相邻面的图案，选出吻合的一组。");
        cube=host.add(root,new LiveCube(host),-1,174,0,6);
        note=host.add(root,new TextView(host),-1,-2,0,4);note.setTextColor(Ui.WHITE);note.setTextSize(14);
        note.setGravity(Gravity.CENTER);
        LinearLayout row=host.add(root,host.box(true),-1,42,0,12);
        host.item(row,"上一组",13,()->go(-1),0);
        host.item(row,"换面观察",13,()->{face=(face+1)%6;draw();},4);
        host.item(row,"下一组",13,()->go(1),4);
        LinearLayout end=host.add(root,host.box(true),-1,46,0,8);
        host.item(end,"返回复核",14,dialog::dismiss,0);
        host.selected(host.item(end,"采用此组",14,()->{dialog.dismiss();accept.apply(options.get(page).clone());},6),true);
        dialog.setContentView(scroll);
        dialog.setOnDismissListener(d->cube.release());
        dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        dialog.getWindow().setLayout(host.dp(Math.min(400,host.getResources().getConfiguration().screenWidthDp-24)),-2);
        face=2;
        for(int j=0;j<6;j++)if(FaceAlignment.turns(n,options.get(0),options.get(1),j)!=0){face=j;break;}
        draw();dialog.show();
    }
    private void go(int delta){page=(page+delta+options.size())%options.size();draw();}
    private void draw(){
        label.setText("核对朝向    "+(page+1)+" / "+options.size());
        cube.scan(n,options.get(page),face,null,0,true,0);
        String front=n==3?Puzzle.COLORS[face]+"心":Puzzle.LABEL[face]+"面";
        int top=ScanPose.above(face,0);
        String above=n==3?Puzzle.COLORS[top]+"心":Puzzle.LABEL[top]+"面";
        note.setText(front+"面向自己，"+above+"朝上\n"+(page<legal?"这组可直接求解":"这组存在扭角异常，需再检查"));
    }
}
