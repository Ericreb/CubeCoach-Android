package dev.cubecoach.vision;

import android.app.AlertDialog;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Diagnosis is read-only until the user explicitly chooses a virtual correction. */
final class CornerDoctor {
    interface Result { void apply(byte[] corrected); }
    private final Ui host;
    private final CornerMath report;
    private final LinearLayout body;
    private final TextView[] choices = new TextView[8];
    private LinearLayout example;
    private CornerMath.Option selection;

    static void show(Ui host, int n, byte[] state, Result callback) {
        if ((n != 2 && n != 3) || state == null || state.length != 6*n*n) {
            host.say("请先录入六面颜色。");
            return;
        }
        new CornerDoctor(host, new CornerMath(n,state)).open(callback);
    }

    private CornerDoctor(Ui host, CornerMath report) {
        this.host = host;
        this.report = report;
        body = host.box(false);
        body.setBackgroundColor(Ui.PANEL);
        body.setPadding(host.dp(15),host.dp(15),host.dp(15),host.dp(14));
    }

    private TextView paragraph(LinearLayout box, String message, int size, int color,
                               boolean bold, int space) {
        TextView t = host.add(box,new TextView(host),-1,-2,0,space);
        t.setText(message);
        t.setTextColor(color);
        t.setTextSize(size);
        t.setLineSpacing(host.dp(1),1);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private void open(Result callback) {
        ScrollView scroll = new ScrollView(host);
        scroll.addView(body);
        AlertDialog.Builder dialog = new AlertDialog.Builder(host).setView(scroll);
        if (report.options.isEmpty()) {
            summary();
            dialog.setPositiveButton("返回录入",null);
        } else {
            alternatives();
            dialog.setNegativeButton("返回复核",null);
            dialog.setPositiveButton("预览此方案",
                    (d,which) -> callback.apply(selection.corrected.clone()));
        }
        dialog.show();
    }

    private void summary() {
        int err = report.error;
        String heading, reason;
        if (err == 0) {
            heading = "八角检查通过";
            reason = "角块组合和扭转总量都符合规则。录入的六面可以正常还原。";
        } else if (err == 5) {
            heading = "只修正一角仍无法还原";
            reason = "扭转总量异常，尝试八角的两种方向后仍有其他问题。"
                    + (report.followingError == 0 ? "请复核六面录入。" : Puzzle.error(report.followingError));
        } else if (err == 4) {
            heading = "角块组合异常";
            reason = "请复核下方标出的角，尤其是顶面和底面的录入方向。单独转动一个角无法修正这些组合。";
        } else {
            heading = err >= 6 && err <= 8 ? "八角通过，棱块需复核" : "八角检查";
            reason = Puzzle.error(err);
        }
        paragraph(body,heading,20,Ui.WHITE,true,0);
        paragraph(body,reason,14,Ui.WHITE,false,6);
        paragraph(body,"颜色依次对应左侧的三个面。每行只检查该角的配色。",13,Ui.MUTED,false,12);
        int[] order = {1,0,2,3,5,4,6,7};
        for (int c : order) {
            boolean ok = report.status[c] == CornerMath.Status.OK;
            LinearLayout row = host.add(body,host.box(true),-1,38,0,4);
            row.setBackground(host.shape(ok ? Ui.SOFT : 0xff532d33,10));
            row.setPadding(host.dp(8),0,host.dp(8),0);
            host.add(row,host.label(CornerMath.NAME[c],14,Ui.WHITE,true),0,-1,1,0);
            StringBuilder colors = new StringBuilder();
            for (int j = 0; j < 3; j++) {
                String side = CornerMath.NAME[c].substring(j,j+1);
                for (int k = 0; k < 3; k++) if (Puzzle.LABEL[CornerMath.FACES[c][k]].equals(side)) {
                    int v = report.state[report.cells[c][k]];
                    if (j != 0) colors.append(" · ");
                    colors.append(v >= 0 && v < 6 ? Puzzle.COLORS[v] : "？");
                }
            }
            TextView palette = host.add(row,host.label(colors.toString(),14,Ui.WHITE,false),0,-1,1.55f,2);
            palette.setGravity(Gravity.CENTER);
            TextView status = host.add(row,host.label(statusText(report.status[c]),13,
                    ok ? Ui.MINT : 0xffffc3b6,true),0,-1,1.22f,3);
            status.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        }
    }

    private static String statusText(CornerMath.Status status) {
        switch (status) {
            case OK: return "正常";
            case INCOMPLETE: return "未填完";
            case REPEATED_COLOR: return "同色重复";
            case OPPOSITE: return "含相对色";
            case MIRRORED: return "顺序镜像";
            default: return "角块重复";
        }
    }

    private void alternatives() {
        paragraph(body,"角块扭转异常",20,Ui.WHITE,true,0);
        paragraph(body,"八角配色都成立，但扭转总量异常。先核对录入。若只拧过一个角，下列 "
                + report.options.size() + " 种修正都能让魔方可解。仅凭当前局面无法确定原来拧了哪一角。",14,Ui.WHITE,false,6);
        paragraph(body,"按录入方向选一个角，查看修正方法",13,Ui.MUTED,false,12);
        int[] order = {1,0,2,3,5,4,6,7};
        LinearLayout row = null;
        for (int j = 0; j < order.length; j++) {
            if (j%4 == 0) row = host.add(body,host.box(true),-1,42,0,5);
            int c = order[j];
            for (CornerMath.Option o : report.options) if (o.corner == c) {
                choices[c] = host.item(row,CornerMath.NAME[c],14,() -> select(o),j%4 == 0 ? 0 : 4);
            }
        }
        example = host.add(body,host.box(false),-1,-2,0,13);
        select(report.options.get(0));
        paragraph(body,"预览只会调整录入的三个色块。请先确认实物朝向，切勿硬拧角块。",13,Ui.MUTED,false,11);
    }

    private void select(CornerMath.Option option) {
        selection = option;
        int c = option.corner;
        for (int i = 0; i < 8; i++) if (choices[i] != null) {
            host.selected(choices[i],i == c);
            choices[i].setSelected(i == c);
        }
        example.removeAllViews();
        String angle = option.clockwise ? "顺时针" : "逆时针";
        paragraph(example,CornerMath.NAME[c]+"角  ·  "+angle+" 120°",17,Ui.MINT,true,0);
        if (option.solved)
            paragraph(example,"此方案能直接还原六面，建议先复核这个角。",13,Ui.MINT,false,3);
        paragraph(example,"从角尖看向魔方中心。下图圈出当前三格，箭头指向每种颜色要移到的面。",13,Ui.WHITE,false,4);
        LinearLayout group = host.add(example,host.box(true),-1,-2,0,6);
        for (int i = 0; i < 3; i++) {
            int slot = option.clockwise ? i : (3-i)%3;
            int f = CornerMath.FACES[c][slot];
            int to = CornerMath.FACES[c][option.destination(slot)];
            int pos = report.cells[c][slot];
            String top = f == 0 ? "后" : f == 3 ? "前" : "上";
            LinearLayout column = host.add(group,host.box(false),0,-2,1,i == 0 ? 0 : 5);
            TextView label = host.add(column,host.label(Puzzle.LABEL[f]+"面 · "+top+"朝上",12,Ui.MUTED,false),-1,22,0,0);
            label.setGravity(Gravity.CENTER);
            host.add(column,new Face(host,report,f,pos),-1,70,0,2);
            String move = Puzzle.COLORS[report.state[pos]]+" → "+Puzzle.LABEL[to]+"面";
            TextView caption = host.add(column,host.label(move,14,Ui.WHITE,true),-1,24,0,1);
            caption.setGravity(Gravity.CENTER);
        }
    }

    private static final class Face extends View {
        final CornerMath report;
        final int face, selected;
        final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
        Face(Ui host, CornerMath report, int f, int index) {
            super(host);
            this.report = report;
            face = f;
            selected = index;
            int offset = index % (report.n*report.n);
            setContentDescription(Puzzle.LABEL[f]+"面第"+(offset/report.n+1)+"行第"+(offset%report.n+1)+"列");
        }
        @Override protected void onDraw(Canvas canvas) {
            int n = report.n;
            float side = Math.min(getWidth(),getHeight());
            float u = side/n, l = (getWidth()-side)/2, t = (getHeight()-side)/2;
            for (int i = 0; i < n*n; i++) {
                float x = l + (i%n + .5f)*u, y = t + (i/n + .5f)*u;
                int p = face*n*n+i;
                ink.setColor(Puzzle.INK[report.state[p]]);
                if (p != selected) ink.setAlpha(145);
                float h = .45f*u;
                ink.setStyle(Paint.Style.FILL);
                canvas.drawRoundRect(x-h,y-h,x+h,y+h,.11f*u,.11f*u,ink);
                if (p == selected) {
                    ink.setStyle(Paint.Style.STROKE);
                    ink.setColor(Ui.BG); ink.setStrokeWidth(.16f*u);
                    canvas.drawCircle(x,y,.26f*u,ink);
                    ink.setColor(Ui.WHITE); ink.setStrokeWidth(.065f*u);
                    canvas.drawCircle(x,y,.26f*u,ink);
                }
            }
        }
    }
}
