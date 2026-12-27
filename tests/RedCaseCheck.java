package dev.cubecoach.vision;

import java.util.Arrays;

/**
 * Classified stickers transcribed from the seven field screenshots.
 * Each observation stands on its own. The images are not a timed video,
 * and no motion or relationship between successive shots is assumed.
 */
public final class RedCaseCheck {
    private static final String INK = "WRGYOB";
    private static final int B = 15, B2 = 16, INVERSE_B = 17;
    private static final int ORANGE = 18, BLUE = 20, BLUE_FLIPPED = 22, RED_FLIPPED = 6;
    private static void check(boolean condition, String what) {
        if (!condition) throw new AssertionError(what);
    }
    private static byte[] colors(String names) {
        byte[] result = new byte[names.length()];
        for (int i=0; i<result.length; ++i) {
            result[i] = (byte)INK.indexOf(names.charAt(i));
            check(result[i]>=0,"transcribed color");
        }
        return result;
    }
    private static byte[] turn(byte[] cube, int move) {
        byte[] copy = cube.clone();
        Puzzle.turn(3,copy,move);
        return copy;
    }
    private static boolean seen(byte[] cube,int grip,String grid) {
        return (Grip.matches(3,cube,colors(grid)) & (1<<grip)) != 0;
    }
    private static int explanations(byte[] cube,String grid) {
        byte[] frame=colors(grid);
        int options = 0;
        for (int m=0;m<18;m++)
            if (Grip.matches(3,turn(cube,m),frame)!=0) options |= 1<<m;
        return options;
    }
    static byte[] initial() {
        // Shot 1, six thumbnails sorted in URFDLB order, solid red filled in.
        byte[] photos=colors("OYYOWYOGB"+"RRRRRRRRR"+"YWWBGBWYG"+
                             "GGBBYWBOW"+"YGYYOWOOO"+"GBBGBOGWW");
        FaceAlignment aligned=FaceAlignment.find(3,photos);
        check(aligned.legal.size()==1 && aligned.twisted.isEmpty(),"unique alignment");
        byte[] cube=aligned.legal.get(0);
        check(Puzzle.check(3,cube)==0 && FaceAlignment.turns(3,photos,cube,2)==2,
              "rotate the green thumbnail by 180 degrees");
        return cube;
    }
    public static void main(String[] args) {
        byte[] cube=initial();
        int[] plan=Grip.compare(3,cube,Puzzle.solve(3,cube),new int[6][]);
        check(plan.length>0 && plan[0]>=0,"route");
        byte[] replay=cube.clone();
        for (int m:plan) Puzzle.turn(3,replay,m);
        check(Puzzle.complete(3,replay),"route playback");
        // Test the specific B move shown, even if a later solver chooses a new route.
        byte[] after=turn(cube,B);
        check(Grip.local(ORANGE,B)==3 && Grip.local(BLUE,B)==6,"same B arrow as R or F");
        // Shot 4. On this grip every sticker, including the right column,
        // is identical BEFORE and AFTER the recommended quarter turn.
        String orange="OOOWOYYGY";
        check(seen(cube,ORANGE,orange) && seen(after,ORANGE,orange),"invisible right turn");
        // Shot 5. Only B2 can produce this among single moves from the initial cube.
        String redColumn="OORWORYGR";
        check(seen(turn(after,B),ORANGE,redColumn) &&
              explanations(cube,redColumn)==(1<<B2),"red column means half turn");
        check(Arrays.equals(turn(turn(cube,B2),INVERSE_B),after),"one corrective quarter turn");
        // Shot 6, then the view in shot 2. The blue grid alone cannot disambiguate
        // a change of grip from a face turn. The red neighbor in shot 3 can.
        check(seen(cube,BLUE,"GBBGBOGWW") && seen(after,BLUE,"GGGWBBWOB"),"blue front arrow");
        String blue="BOWBBWGGG",red="BRRORRWRR";
        check(seen(cube,23,blue) && seen(after,BLUE_FLIPPED,blue) &&
              seen(turn(cube,INVERSE_B),BLUE,blue),"blue-only ambiguity");
        check(Grip.world(BLUE_FLIPPED,1)==RED_FLIPPED/4 &&
              Grip.world(BLUE_FLIPPED,0)==Grip.world(RED_FLIPPED,0),"adjacent poses");
        check(seen(after,RED_FLIPPED,red) && explanations(cube,red)==(1<<B),
              "red neighbor confirms correct move");
        // Choose the white view to give instructions. Yellow alone leaves B and B2 tied.
        check(seen(cube,0,"OYYOWYOGB") && seen(after,0,"RRROWYOGB") &&
              explanations(cube,"RRROWYOGB")==1<<B,"white distinctly confirms B");
        check(explanations(cube,"GGBBYWYYO")==((1<<B)|(1<<B2)),"yellow tie");
        // Shot 7. Its two visible faces cannot be treated as the expected
        // first move. Enumerate short fits without assuming this is the actual history.
        int fits=0;
        for (int m=0;m<18;m++) for (int n=0;n<18;n++) {
            byte[] s=turn(turn(cube,m),n);
            if (seen(s,BLUE_FLIPPED,"GGGWBBYGB") && seen(s,RED_FLIPPED,"YRRYRRWOB")) {
                check(m==INVERSE_B && n==0,"unexpected two-move fit");
                fits++;
            }
        }
        check(fits==1,"distinct two-move fit");
        System.out.println("PASS red-face field case, "+plan.length+" steps (first "+Puzzle.code(plan[0])+
            "), invisible R, B2 correction, blue ambiguity, red/white evidence, 324 two-turn fits checked");
    }
}
