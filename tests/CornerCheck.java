package dev.cubecoach.vision;

import java.util.Arrays;
import java.util.Random;

public final class CornerCheck {
    private static void expect(boolean x) { if (!x) throw new AssertionError(); }

    // Hard-coded locations in external URFDLB facelet notation, independent
    // of the app's projection math. Each triple is in clockwise order.
    private static int[][] corners(int n) {
        int s = n*n, r = n-1, b = n*(n-1);
        return new int[][] {
            {s-1,s,2*s+r}, {b,2*s,4*s+r}, {0,4*s,5*s+r}, {r,5*s,s+r},
            {3*s+r,3*s-1,s+b}, {3*s,5*s-1,2*s+b}, {3*s+b,6*s-1,4*s+b}, {4*s-1,2*s-1,5*s+b}
        };
    }
    private static void swap(byte[] a, int i, int j) {
        byte t = a[i]; a[i] = a[j]; a[j] = t;
    }
    private static byte[] inject(byte[] a, int[] pos, int step) {
        byte[] b = a.clone();
        for (int j = 0; j < 3; j++) b[pos[(j+step)%3]] = a[pos[j]];
        return b;
    }
    private static void set(byte[] b, int[] pos, int x, int y, int z) {
        b[pos[0]] = (byte)x; b[pos[1]] = (byte)y; b[pos[2]] = (byte)z;
    }

    private static void negative(int n, int[][] pos) {
        byte[] a = Puzzle.clean(n);
        swap(a, pos[1][0], pos[1][1]);
        CornerMath mirror = new CornerMath(n,a);
        expect(mirror.error == 4 && mirror.status[1] == CornerMath.Status.MIRRORED && mirror.options.isEmpty());
        a = Puzzle.clean(n);
        set(a, pos[0], 0,2,4); set(a, pos[5], 3,2,1);
        CornerMath repeated = new CornerMath(n,a);
        expect(repeated.error == 4 && repeated.options.isEmpty());
        for (int i : new int[]{0,1,4,5}) expect(repeated.status[i] == CornerMath.Status.DUPLICATE);
        a = Puzzle.clean(n);
        a[pos[6][0]] = -1;
        CornerMath missing = new CornerMath(n,a);
        expect(missing.error == 1 && missing.status[6] == CornerMath.Status.INCOMPLETE && missing.options.isEmpty());
        a = Puzzle.clean(n);
        a[pos[0][1]] = 0;
        CornerMath same = new CornerMath(n,a);
        expect(same.error == 2 && same.status[0] == CornerMath.Status.REPEATED_COLOR && same.options.isEmpty());
        a[pos[0][1]] = 3;
        expect(new CornerMath(n,a).status[0] == CornerMath.Status.OPPOSITE);
        a = inject(inject(Puzzle.clean(n),pos[0],1),pos[5],2);
        CornerMath netZero = new CornerMath(n,a);
        expect(netZero.error == 0 && netZero.options.isEmpty());
        if (n == 3) {
            a = Puzzle.clean(n);
            swap(a, 5, 10);
            CornerMath flipped = new CornerMath(n,a);
            expect(flipped.error == 7 && flipped.options.isEmpty());
            CornerMath mixed = new CornerMath(n,inject(a,pos[2],1));
            expect(mixed.error == 5 && mixed.options.isEmpty() && mixed.followingError == 7);
            a = Puzzle.clean(n);
            swap(a,10,19);
            mixed = new CornerMath(n,inject(a,pos[3],2));
            expect(mixed.error == 5 && mixed.options.isEmpty() && mixed.followingError == 8);
        }
    }

    public static void main(String[] args) {
        Random rng = new Random(7381);
        int cases = 0, options = 0, solved = 0;
        for (int n : new int[]{2,3}) {
            int[][] pos = corners(n);
            for (int trial = 0; trial < 8; trial++) {
                byte[] base = trial == 0 ? Puzzle.clean(n) : Puzzle.mixed(n,rng);
                CornerMath plain = new CornerMath(n,base);
                expect(plain.error == 0 && plain.options.isEmpty());
                expect(Arrays.deepEquals(plain.cells,pos));
                for (CornerMath.Status s : plain.status) expect(s == CornerMath.Status.OK);
                for (int i = 0; i < 8; i++) for (int step = 1; step <= 2; step++) {
                    byte[] damaged = inject(base, pos[i], step);
                    byte[] snapshot = damaged.clone();
                    CornerMath report = new CornerMath(n,damaged);
                    expect(report.error == 5 && report.options.size() == 8);
                    expect(Arrays.equals(snapshot,damaged));
                    cases++;
                    int mask = 0;
                    for (CornerMath.Option o : report.options) {
                        options++;
                        mask |= 1 << o.corner;
                        expect(o.clockwise == (step == 2));
                        expect(Arrays.equals(base,o.corrected) == (o.corner == i));
                        expect(Puzzle.check(n,o.corrected) == 0);
                        for (int k = 0; k < 3; k++) {
                            int t = o.destination(k);
                            expect(damaged[pos[o.corner][k]] == o.corrected[pos[o.corner][t]]);
                        }
                        int changes = 0;
                        for (int k = 0; k < snapshot.length; k++)
                            if (o.corrected[k] != snapshot[k]) changes++;
                        expect(changes == 3);
                        if (trial == 1 && step == 1) {
                            byte[] replay = o.corrected.clone();
                            for (int m : Puzzle.solve(n,replay)) {
                                expect(m >= 0 && m < 18);
                                Puzzle.turn(n,replay,m);
                            }
                            expect(Puzzle.complete(n,replay));
                            solved++;
                        }
                    }
                    expect(mask == 255);
                    if (trial == 0) expect(report.options.get(0).corner == i && report.options.get(0).solved);
                }
            }
            negative(n,pos);
        }
        System.out.println("PASS corner checks: " + cases + " twisted states, " +
                options + " legal candidates, " + solved + " solver replays, malformed and mixed inputs");
    }
}
