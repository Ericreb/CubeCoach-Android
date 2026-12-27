package dev.cubecoach.vision;
import java.nio.ByteBuffer;
final class Engine {
    static { System.loadLibrary("coach"); }
    static native long create();
    static native void destroy(long ptr);
    static native void reset(long ptr,int turns);
    static native void demo(int[] argb,int n,float x,float y,float angle,boolean block,int pattern);
    static native void follow(int[] argb,int w,int h,int n,int x,int y,int side,int[] result);
    static native void sample(int[] argb,int w,int h,int n,int x,int y,int side,int[] result);
    static native void analyze(long ptr,int[] argb,int w,int h,int n,int[] result);
    static native boolean lines(int[] pixels,int w,int h,float cx,float cy,float span,float roll,int order,float[] result);
    static native void registerCube(int[] pixels,int w,int h,byte[] state,float[] data);
    static native int flow(int[] before,int[] after,int w,int h,float cx,float cy,float span,float[] result);
    static native boolean convert(ByteBuffer[] src,int[] strides,int rotation,int[] dst,int w,int h);
}
