package dev.cubecoach.vision;
import java.util.*;
import static dev.cubecoach.vision.FlankCheck.*;

public final class Visual70Check {
    private static void require(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    private static double error(float[] a,float[] b){
        double trace=0;
        for(int i=0;i<9;i++)trace+=a[i]*b[i];
        return Math.toDegrees(Math.acos(Math.max(-1,Math.min(1,(trace-1)*.5))));
    }
    public static void main(String[] args){
        byte[] cube=RedCaseCheck.initial();
        int[] a=frame(cube,8,0,0,0),b=frame(cube,8,0,0,6);
        float[] d=new float[7];
        int n=Engine.flow(a,b,240,320,120,160,134,d);
        System.out.println("Flow: "+n+" landmarks, "+Math.toDegrees(d[2])+" deg");
        require(n>=6&&Math.abs(Math.toDegrees(d[2])-6)<2,"failed roll");
        for(int y=104;y<195;y++)Arrays.fill(b,y*240+116,y*240+152,0xffb37551);
        n=Engine.flow(a,b,240,320,120,160,134,d);
        require(n>=5&&Math.abs(Math.toDegrees(d[2])-6)<2,"occluded roll");
        require(Engine.flow(a,new int[a.length],240,320,120,160,134,d)==0,"tracked blank");
        VisualPose vis=new VisualPose();Optics optics=new Optics();
        require(vis.update(null,8,0,-1,0,true,2000),"missing first pose");
        optics.points=12;optics.delta[6]=.83f;optics.delta[2]=.05f;
        for(int i=1;i<=8;i++)require(vis.update(optics,-1,0,-1,0,false,2000+i*33),"short loss");
        float[] expected=new float[9];
        LiveGeometry.observedBasis(8,.40f,-1,0,expected);
        require(error(vis.basis,expected)<.05,"failed propagation");
        require(!vis.update(optics,-1,0,-1,0,false,3100),"stale motion");
        // The first uncertain face after a gap needs consecutive observations.
        // A reset on every frame would prevent it from ever collecting them.
        optics=new Optics();optics.weak=true;
        for(int i=0;i<4;i++)
            require(vis.update(optics,4,0,-1,0,false,3133+33*i)==(i==3),"weak reacquisition "+i);
        require(vis.grip==4&&vis.source==VisualPose.GRID,"wrong face after loss");
        // Even good uninterrupted flow cannot extend the last absolute
        // measurement indefinitely. No phantom movement on relock.
        optics.points=12;optics.delta[6]=.9f;optics.delta[2]=.01f;
        for(int i=1;i<=21;i++)
            require(vis.update(optics,-1,0,-1,0,false,3232+i*33)==(i<=20),"flow timeout "+i);
        require(vis.source==VisualPose.LOST,"unbounded prediction");
        require(vis.update(null,8,0,-1,0,true,4300)&&vis.grip==8,"relock after expiry");
        LiveGeometry.observedBasis(8,0,-1,0,expected);
        require(error(vis.basis,expected)<.05,"stale roll on relock");
        double sum=0;int total=0,small=0,missing=0;
        for(int edge=0;edge<4;edge++){
            Scan s=new Scan(3);s.follow=true;
            optics=new Optics();vis=new VisualPose();
            for(int k=0;k<=60;k++){
                float tilt=k*1.5f;
                int[] pixels=frame(cube,8,edge,tilt,6);
                long now=4000+k*33;
                s.push(pixels,240,320,.5f,.5f,.68f,now);
                Flank side=s.edge<0?s.wide(pixels):null;
                optics.read(pixels,s,side,now);
                int e=side==null?s.edge:side.edge;
                byte[] front=side==null?s.cells:side.front,back=side==null?s.neighbor:side.cells;
                int g=e>=0?Witness.pose(front[4],back[4],e):
                    s.located&&s.quality>=8?Grip.single(Grip.matches(3,cube,s.cells)):-1;
                boolean ok=vis.update(optics,g,side==null?s.roll:side.roll,e,
                    side==null?s.tilt:side.tilt,g>=0,now);
                if(!ok){missing++;continue;}
                LiveGeometry.observedBasis(8,(float)Math.toRadians(6),edge,(float)Math.toRadians(tilt),expected);
                double err=error(expected,vis.basis);
                if(args.length>0)System.out.printf(Locale.US,"%d %.1f upright=%.2f err=%.2f %s %d%n",edge,tilt,vis.degrees,err,vis.name(),g);
                if(err<14)small++;sum+=err;total++;
            }
        }
        System.out.printf(Locale.US,"Quarter-turns: %d / 244, below 14 deg %d, mean error %.2f deg, missing %d%n",total,small,sum/total,missing);
        require(total>=215&&small>=200&&sum/total<12,"unstable slope or handoff");
    }
}
