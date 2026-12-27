import java.awt.geom.*;
import java.util.*;
class Paint {
 static final int ANTI_ALIAS_FLAG=1;
 enum Cap {ROUND} enum Join {ROUND} enum Align {CENTER} enum Style {FILL, STROKE}
 Paint(int f){} void setStrokeCap(Cap v){} void setStrokeJoin(Join v){}
 void setTypeface(int a){} void setTextAlign(Align a){} void setStrokeWidth(float v){}
 void setStyle(Style s){} void setColor(int c){} void setTextSize(float s){}
 float measureText(String s){return 150;}float ascent(){return -70;}float descent(){return 25;}
}
class Typeface{static final int DEFAULT_BOLD=1;}
class RectF{float l,t,r,b;RectF(float l,float t,float r,float b){this.l=l;this.t=t;this.r=r;this.b=b;}}
class Rect {int left=0,top=0,right=1080,bottom=1640;int width(){return right-left;}int height(){return bottom-top;}float exactCenterX(){return width()/2f;}float exactCenterY(){return height()/2f;}}
class Path{
 Path2D.Float p=new Path2D.Float(); void set(Path x){p=(Path2D.Float)x.p.clone();}
 void rewind(){p.reset();} void close(){p.closePath();} void lineTo(float x,float y){p.lineTo(x,y);} void moveTo(float x,float y){p.moveTo(x,y);}
 void quadTo(float cx,float cy,float x,float y){p.quadTo(cx,cy,x,y);}
 void addArc(RectF r,float start,float sweep){p.append(new Arc2D.Float(r.l,r.t,r.r-r.l,r.b-r.t,-start,-sweep,Arc2D.OPEN),false);}
}
class PathMeasure{
 float length;ArrayList<float[]> pts=new ArrayList<>();
 void setPath(Path p,boolean closed){
   float[] pt=new float[2];float[] prev=null;
   for(PathIterator i=p.p.getPathIterator(null,.001);!i.isDone();i.next()){
     i.currentSegment(pt);if(prev!=null)length+=Math.hypot(pt[0]-prev[0],pt[1]-prev[1]);
     pts.add(new float[]{pt[0],pt[1],length});prev=pt.clone();
   }
 }
 float getLength(){return length;}
 boolean getSegment(float s,float e,Path p,boolean b){return s>=0&&s<e&&e<=length;}
 boolean getPosTan(float d,float[] target,float[] n){
   for(int j=1;j<pts.size();j++){
     float[] end=pts.get(j),a=pts.get(j-1);
     if(end[2]<d)continue;
     float q=(d-a[2])/(end[2]-a[2]);
     for(int i=0;i<2;i++)target[i]=a[i]+q*(end[i]-a[i]);
     return true;
   }
   return false;
 }
}
class Canvas{
 Stack<AffineTransform> hist=new Stack<>();AffineTransform matrix=new AffineTransform();
 Point2D head;int paths;
 boolean getClipBounds(Rect r){return true;}
 int save(){hist.push((AffineTransform)matrix.clone());return hist.size();}
 void restoreToCount(int i){while(hist.size()>=i)matrix=hist.pop();}
 void translate(float x,float y){matrix.translate(x,y);}void scale(float x,float y){matrix.scale(x,y);}
 void rotate(float a){matrix.rotate(Math.toRadians(a));}
 void drawRoundRect(float a,float b,float c,float d,float e,float f,Paint p){}
 void drawText(String s,float x,float y,Paint p){}
 void drawPath(Path p,Paint paint){paths++;}void drawCircle(float x,float y,float r,Paint paint){head=matrix.transform(new Point2D.Float(x,y),null);}
}
class ArrowTest{
 static void ok(boolean b,String msg){if(!b)throw new AssertionError(msg);}
 static void checkTail(Canvas c){ok(c.paths==2&&c.head==null&&c.hist.empty()&&c.matrix.isIdentity(),"static base");}
 public static void main(String[]args){
  GuideArrow g=new GuideArrow();PivotArrow p=new PivotArrow();
  int total=0;
  for(int n:new int[]{2,3})for(int m=0;m<15;m++)for(double angle:new double[]{0,.37,-.76,1.57,2.234,-3.10}){
   int f=m/3,dir=m%3==2?-1:1;
   Canvas c=new Canvas();g.draw(c,0,0,1000,(float)angle,n,m,0);checkTail(c);
   Point2D prev=null;
   for(int step=1;step<=18;step++){
    c=new Canvas();g.draw(c,0,0,1000,(float)angle,n,m,step/20f);
    ok(c.paths==9&&c.head!=null&&c.hist.empty()&&c.matrix.isIdentity(),"flow body");
    Point2D h=AffineTransform.getRotateInstance(-angle).transform(c.head,null);
    if(prev!=null){
     double x=h.getX(),y=h.getY(),dx=x-prev.getX(),dy=y-prev.getY();
     double delta=f==0?-dx:f==1?-dy:f==3?dx:f==4?dy:prev.getX()*y-prev.getY()*x;
     ok(delta*dir>0,"local turn "+m+",step "+step);
    }
    prev=h;total++;
   }
  }
  for(int e=0;e<4;e++){
   Canvas c=new Canvas();p.draw(c,2,540,820,600,e,0);checkTail(c);
   Point2D prev=null;
   for(int step=1;step<=18;step++){
    c=new Canvas();p.draw(c,2,540,820,600,e,step*72);
    ok(c.paths==9&&c.head!=null&&c.hist.empty()&&c.matrix.isIdentity(),"pivot body");
    if(prev!=null){
      double dx=c.head.getX()-prev.getX(),dy=c.head.getY()-prev.getY();
      ok((e==0?dy:e==1?-dx:e==2?-dy:dx)>0,"pivot "+e+" step "+step);
    }
    prev=c.head;total++;
   }
  }
  System.out.println("PASS "+total+" animated samples with static controls across 2/3, 15 moves x 6 rolls and 4 pivots");
 }
}
