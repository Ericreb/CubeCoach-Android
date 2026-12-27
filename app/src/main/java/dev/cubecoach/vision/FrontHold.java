package dev.cubecoach.vision;

/**
 * Decide whether we may display the SAME green F cue after a brief tilt.
 * A still face alone is ambiguous after losing the pose. Check that sparse
 * optical flow stayed connected and saw very little axial rotation. This
 * path cannot accept a move, supply stickers or pick a different grip.
 */
final class FrontHold {
    private int grip=-1,span,frames;
    private long start,last,tracked;
    private float roll,absolute,net;
    void reset(){grip=-1;}

    void lock(Sight b,Scan s,PartialGuide p,int g,long now){
        reset();
        if(b.n!=3||g<0||g/4!=b.move/3||s.optics==null||s.oblique||!s.located||
                !s.aligned||s.quality!=9||s.seen!=9||p.visible!=9||p.masked||
                Grip.single(Grip.matches(3,b.tracker.state,s.cells))!=g||
                Grip.single(Grip.matches(3,b.tracker.after[b.move],s.cells))==g)return;
        grip=g;roll=s.roll;span=s.side;
        start=last=tracked=now;net=absolute=0;frames=0;
    }
    private boolean lost(){reset();return false;}
    boolean same(Follow f,Scan s,int top,long now){
        if(grip<0)return false;
        Sight b=f.base;
        Optics o=s.optics;
        if(f.heldGrip!=grip||b.other>=0||!b.tracker.armed||s.oblique||f.flank!=null||
                now<=last||now-last>90||now-start>2100||o==null||
                top>=0&&top!=Grip.world(grip,0))return lost();
        last=now;
        // A single failed flow fit is tolerated for at most 65 ms.
        if(now-tracked>90)return lost();
        if(o.points<5||!(o.delta[6]>=.36f))return now-tracked>65?lost():false;
        tracked=now;frames++;
        float d=o.delta[2];
        absolute+=Math.abs(d);net+=d;
        if(!(absolute<.61f&&Math.abs(net)<.26f))return lost();

        if(!s.located||!s.aligned||s.seen!=9||s.quality!=9||s.evidence<75||
                f.partial.masked||f.partial.visible!=9)return false;
        if(Math.abs(s.side-span)>.23f*span||Math.abs(s.roll-roll)>.27f||
                Grip.single(Grip.matches(3,b.tracker.state,s.cells))!=grip)return lost();
        return frames>=4&&s.stable&&b.settled&&b.tracker.unchanged&&b.pose==grip;
    }
}
