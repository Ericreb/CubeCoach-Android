#include <jni.h>
#include "puzzle.hpp"
namespace {
puzzle::Facelets read(JNIEnv* env,jbyteArray input,int n){
    if(!input||(n!=2&&n!=3)||env->GetArrayLength(input)!=n*n*6)return {};
    puzzle::Facelets s(n*n*6);
    env->GetByteArrayRegion(input,0,n*n*6,reinterpret_cast<jbyte*>(s.data()));
    return s;
}
}
#define CUBE(name) Java_dev_cubecoach_vision_Puzzle_##name
extern "C" JNIEXPORT void JNICALL CUBE(turn)(JNIEnv* env,jclass,jint n,jbyteArray input,jint move){
    auto s=read(env,input,n);
    if(s.empty())return;
    puzzle::turn(n,s,move);
    env->SetByteArrayRegion(input,0,n*n*6,reinterpret_cast<const jbyte*>(s.data()));
}
extern "C" JNIEXPORT jint JNICALL CUBE(check)(JNIEnv* env,jclass,jint n,jbyteArray input){
    return puzzle::check(n,read(env,input,n));
}
extern "C" JNIEXPORT jintArray JNICALL CUBE(solve)(JNIEnv* env,jclass,jint n,jbyteArray input){
    auto s=read(env,input,n);puzzle::Path answer;
    int err=puzzle::solve(n,s,answer);
    if(err)answer={-err};
    jintArray r=env->NewIntArray(static_cast<jsize>(answer.size()));
    if(r&&!answer.empty())env->SetIntArrayRegion(r,0,static_cast<jsize>(answer.size()),answer.data());
    return r;
}
