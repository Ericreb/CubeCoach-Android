package dev.cubecoach.vision;

import java.util.ArrayList;
import java.util.List;

/** A single corner correction changes only the three stickers at that position.
 * Never infer who twisted which piece from a nonzero twist sum. */
final class CornerMath {
    // In every row the three face normals have negative triple product.
    // Moving sticker 0 to 1 to 2 is clockwise looking from this corner at the core.
    static final int[][] FACES = {
        {0,1,2}, {0,2,4}, {0,4,5}, {0,5,1},
        {3,2,1}, {3,4,2}, {3,5,4}, {3,1,5}
    };
    static final String[] NAME = {
        "前右上", "前左上", "后左上", "后右上", "前右下", "前左下", "后左下", "后右下"
    };
    // Status describes the three stickers' identity only. Orientation is a global check.
    enum Status { OK, INCOMPLETE, REPEATED_COLOR, OPPOSITE, MIRRORED, DUPLICATE }
    static final class Option {
        final int corner;
        final boolean clockwise, solved;
        final byte[] corrected;
        Option(int n, int c, boolean cw, byte[] state) {
            corner = c;
            clockwise = cw;
            corrected = state;
            solved = Puzzle.complete(n, corrected);
        }
        int destination(int slot) { return (slot + (clockwise ? 1 : 2)) % 3; }
    }

    final int n, error;
    final byte[] state;
    final int[][] cells = new int[8][3];
    final Status[] status = new Status[8];
    final List<Option> options = new ArrayList<>(8);
    // The native validator checks corner orientation before edge validity.
    // A nonzero value can reveal a second fault hidden behind the twist error.
    int followingError;

    CornerMath(int size, byte[] input) {
        if ((size != 2 && size != 3) || input == null || input.length != 6*size*size)
            throw new IllegalArgumentException("Expected 24 or 54 facelets");
        n = size;
        state = input.clone();
        error = Puzzle.check(n, state);
        int[] identities = new int[8];
        int[] counts = new int[8];
        for (int c = 0; c < 8; c++) {
            int[] xyz = new int[3];
            for (int f : FACES[c])
                for (int j = 0; j < 3; j++) xyz[j] += Puzzle.AX[f][j];
            for (int slot = 0; slot < 3; slot++) {
                int f = FACES[c][slot];
                int row = dot(xyz, Puzzle.Y[f]) > 0 ? n-1 : 0;
                int col = dot(xyz, Puzzle.X[f]) > 0 ? n-1 : 0;
                cells[c][slot] = f*n*n + row*n + col;
            }
            identities[c] = classify(c);
            if (identities[c] >= 0) counts[identities[c]]++;
        }
        for (int c = 0; c < 8; c++) {
            if (identities[c] >= 0)
                status[c] = counts[identities[c]] == 1 ? Status.OK : Status.DUPLICATE;
        }
        if (error != 5) return;
        for (int c = 0; c < 8; c++) for (int step = 1; step <= 2; step++) {
            byte[] test = state.clone();
            for (int k = 0; k < 3; k++)
                test[cells[c][(k+step)%3]] = state[cells[c][k]];
            int code = Puzzle.check(n, test);
            if (code == 0) {
                Option o = new Option(n, c, step == 1, test);
                if (o.solved) options.add(0, o);
                else options.add(o);
            } else if (code != 5) {
                followingError = code;
            }
        }
    }

    private int classify(int c) {
        int a = state[cells[c][0]], b = state[cells[c][1]], d = state[cells[c][2]];
        if (a < 0 || b < 0 || d < 0 || a > 5 || b > 5 || d > 5)
            status[c] = Status.INCOMPLETE;
        else if (a == b || b == d || d == a)
            status[c] = Status.REPEATED_COLOR;
        else if (a%3 == b%3 || b%3 == d%3 || d%3 == a%3)
            status[c] = Status.OPPOSITE;
        else {
            for (int k = 0; k < 8; k++) for (int j = 0; j < 3; j++) {
                int[] t = FACES[k];
                if (t[j] == a && t[(j+1)%3] == b && t[(j+2)%3] == d) return k;
            }
            status[c] = Status.MIRRORED;
        }
        return -1;
    }

    private static int dot(int[] a, int[] b) {
        return a[0]*b[0] + a[1]*b[1] + a[2]*b[2];
    }
}
