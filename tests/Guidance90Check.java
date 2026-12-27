package dev.cubecoach.vision;

public final class Guidance90Check {
    private static void check(boolean b,String msg){ if(!b)throw new AssertionError(msg); }
    public static void main(String[] args){
        Guidance hint=new Guidance();
        int cases=0;
        for(int g=0;g<24;g++)for(int e=0;e<4;e++){
            int front=g/4;
            hint.reset();
            hint.update(false,false,false,false,e,g,front,0);
            check(hint.phase==Guidance.NONE,"simultaneous turn and tilt");
            hint.update(true,false,false,false,e,g,front,100);
            check(hint.phase==Guidance.WAIT,"checking must precede tilt");
            hint.update(true,false,false,true,e,g,front,470);
            check(hint.phase==Guidance.WAIT,"pending front turn");
            hint.update(true,false,false,false,e,g,front,500);
            int center=Grip.world(g,new int[]{0,1,3,4}[e]);
            check(hint.phase==Guidance.TILT&&hint.center==center&&hint.edge==e,"wrong neighbor");
            check(hint.reveal().contains(Puzzle.COLORS[center]+"色"),"missing color");
            hint.update(true,true,false,false,e,g,front,530);
            check(hint.phase==Guidance.PAIR&&hint.edge<0&&hint.center<0,"already tilted");
            hint.update(true,false,false,false,e,g,(front+1)%6,560);
            check(hint.phase==Guidance.NONE,"stale tilt after regrip");
            hint.update(true,false,true,false,e,g,front,620);
            check(hint.phase==Guidance.TILT&&hint.center<0,"guessed roll");
            hint.update(false,false,false,false,e,g,front,660);
            check(hint.phase==Guidance.NONE&&hint.edge<0,"stale guide");
            cases++;
        }
        check(Guidance.rear(15).contains("左")&&Guidance.rear(17).contains("右")&&
            Guidance.rear(16).contains("半圈")&&Guidance.hold(3,16).contains("哪边"),"B notation");
        check(Guidance.hold(2,15).contains("一层")&&Guidance.hold(3,15).contains("两层"),"lock");
        Guidance.RearReminder reminder=new Guidance.RearReminder();
        for(int i=0;i<24;i++)check(reminder.update(16,1,i*100).contains("演示"),"premature prompt");
        check(reminder.update(16,1,2400).contains("右边靠近镜头"),"invisible rear turn");
        check(reminder.update(16,2,2500).contains("演示"),"stale right side");
        check(reminder.update(16,-1,2600).isEmpty(),"unknown side");
        check(reminder.update(6,1,2700).isEmpty(),"front cue");
        System.out.println("PASS "+cases+" grip/edge checks for turn, wait, tilt, pair and regrip; B, B2, B' labels");
    }
}
