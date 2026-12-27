#include <jni.h>
#include "vision.hpp"
#include "lesson.hpp"
#include "scene.hpp"
#include <time.h>
#include <math.h>
namespace {
struct Session { cube::Tracker tracker; cube::Lesson lesson; };
static int sat(int v){return v<0?0:v>255?255:v;}
static long long micros() {
    timespec t{};
    clock_gettime(CLOCK_MONOTONIC,&t);
    return t.tv_sec*1000000LL+t.tv_nsec/1000;
}
bool pixelsOK(JNIEnv* e,jintArray a,int w,int h) {
    return a && w>0 && h>0 && w<=320 && h<=320 && w*h<=76800 && e->GetArrayLength(a)>=w*h;
}
}
#define API(name) Java_dev_cubecoach_vision_Engine_##name
extern "C" JNIEXPORT jlong JNICALL API(create)(JNIEnv*,jclass){
    return reinterpret_cast<jlong>(new Session{});
}
extern "C" JNIEXPORT void JNICALL API(destroy)(JNIEnv*,jclass,jlong ptr){
    delete reinterpret_cast<Session*>(ptr);
}
extern "C" JNIEXPORT void JNICALL API(reset)(JNIEnv*,jclass,jlong ptr,jint turns){
    auto s=reinterpret_cast<Session*>(ptr);
    if(s){s->tracker.reset();s->lesson.reset(turns);}
}
extern "C" JNIEXPORT void JNICALL API(demo)(JNIEnv* e,jclass,jintArray pix,jint n,
        jfloat x,jfloat y,jfloat angle,jboolean block,jint pattern){
    if(!pixelsOK(e,pix,320,240) || (n!=2 && n!=3))return;
    auto p=e->GetIntArrayElements(pix,nullptr);
    if(!p)return;
    cube::scene(reinterpret_cast<uint32_t*>(p),320,240,n,x,y,127,angle,block,pattern);
    e->ReleaseIntArrayElements(pix,p,0);
}
extern "C" JNIEXPORT void JNICALL API(analyze)(JNIEnv* e,jclass,jlong ptr,jintArray pix,
        jint w,jint h,jint n,jintArray result) {
    if(!ptr || !pixelsOK(e,pix,w,h) || (n!=2&&n!=3) || e->GetArrayLength(result)<35)return;
    auto p=e->GetIntArrayElements(pix,nullptr);
    if(!p)return;
    auto s=reinterpret_cast<Session*>(ptr);
    auto t=micros();
    auto r=s->tracker.push(reinterpret_cast<uint32_t*>(p),w,h,n);
    auto& f=r.face;
    jint o[35]={int(r.state),r.streak,f.score,r.local};
    for(int i=0;i<4;i++){
        cube::Vec v=f.origin+f.col*((i==1||i==2)?n-.5f:-.5f)+f.row*(i>=2?n-.5f:-.5f);
        o[4+2*i]=int(v.x+.5f);o[5+2*i]=int(v.y+.5f);
    }
    o[30]=s->lesson.observe(r,n);
    for(int i=0;i<n*n;++i){o[12+i]=f.cells[i];o[21+i]=s->lesson.goal[i];}
    o[31]=s->lesson.ready;o[32]=s->lesson.complete;o[33]=s->lesson.turns;
    o[34]=int(micros()-t);
    e->ReleaseIntArrayElements(pix,p,JNI_ABORT);
    e->SetIntArrayRegion(result,0,35,o);
}
// For Camera2 YUV_420_888, account for independent row strides, chroma pixel
// strides, buffer positions (Java passes slices) and sensor/display rotation.
extern "C" JNIEXPORT jboolean JNICALL API(convert)(JNIEnv* e,jclass,jobjectArray planes,
        jintArray desc,jint rot,jintArray dst,jint w,jint h) {
    if(!pixelsOK(e,dst,w,h) || e->GetArrayLength(planes)!=3 || e->GetArrayLength(desc)!=8)
        return false;
    jint d[8];e->GetIntArrayRegion(desc,0,8,d);
    int sw=d[6],sh=d[7];
    if(sw<=0 || sh<=0 || sw>16384 || sh>16384) return false;
    const uint8_t* src[3];
    for(int k=0;k<3;k++){
        jobject plane=e->GetObjectArrayElement(planes,k);
        src[k]=static_cast<const uint8_t*>(e->GetDirectBufferAddress(plane));
        int div=k==0?1:2;
        if(!src[k] || d[k]<=0 || d[k]>262144 || d[k+3]<=0 || d[k+3]>16 ||
            int64_t((sh-1)/div)*d[k]+int64_t((sw-1)/div)*d[k+3]>=e->GetDirectBufferCapacity(plane))return false;
    }
    jint* out=e->GetIntArrayElements(dst,nullptr);
    if(!out)return false;
    bool swap=rot==90||rot==270;
    int rw=swap?sh:sw, rh=swap?sw:sh;
    int cropW=rw*h>rh*w?rh*w/h:rw, cropH=rw*h>rh*w?rh:rw*h/w;
    for(int j=0;j<h;j++) for(int i=0;i<w;i++) {
        int x=(rw-cropW)/2+i*cropW/w,y=(rh-cropH)/2+j*cropH/h;
        int a=rot==90?y:rot==180?sw-1-x:rot==270?sw-1-y:x;
        int b=rot==90?sh-1-x:rot==180?sh-1-y:rot==270?x:y;
        int lum=298*(src[0][b*d[0]+a*d[3]]-16);
        int u=src[1][b/2*d[1]+a/2*d[4]]-128,v=src[2][b/2*d[2]+a/2*d[5]]-128;
        out[j*w+i]=0xff000000u|(sat((lum+409*v+128)>>8)<<16)|
                   (sat((lum-100*u-208*v+128)>>8)<<8)|sat((lum+516*u+128)>>8);
    }
    e->ReleaseIntArrayElements(dst,out,0);
    return true;
}

#include "guided.hpp"
// Input coordinates are measured on the same upright frame as the overlay.
extern "C" JNIEXPORT void JNICALL API(sample)(JNIEnv* e,jclass,jintArray pix,
    jint w,jint h,jint n,jint x,jint y,jint side,jintArray result){
    if(!pixelsOK(e,pix,w,h)||!result||e->GetArrayLength(result)<30)return;
    auto p=e->GetIntArrayElements(pix,nullptr);
    if(!p)return;
    auto grid=cube::guided(reinterpret_cast<uint32_t*>(p),w,h,n,x,y,side);
    e->ReleaseIntArrayElements(pix,p,JNI_ABORT);
    jint out[30]{};
    for(int i=0;i<9;++i){
        out[i]=grid.color[i]; out[i+9]=grid.agreement[i]; out[i+18]=grid.rgb[i];
    }
    out[27]=grid.robust;out[28]=grid.horizontal;out[29]=grid.vertical;
    e->SetIntArrayRegion(result,0,30,out);
}

#include "follow.hpp"
extern "C" JNIEXPORT void JNICALL API(follow)(JNIEnv* e,jclass,jintArray pix,
    jint w,jint h,jint n,jint x,jint y,jint side,jintArray result){
    if(!pixelsOK(e,pix,w,h)||!result||e->GetArrayLength(result)<35)return;
    auto p=e->GetIntArrayElements(pix,nullptr);
    if(!p)return;
    auto a=reinterpret_cast<uint32_t*>(p);
    auto fit=cube::follow(a,w,h,n,x,y,side);
    auto grid=fit.evidence?fit.grid:cube::guided(a,w,h,n,x,y,side);
    e->ReleaseIntArrayElements(pix,p,JNI_ABORT);
    jint out[63]{};
    for(int i=0;i<9;++i){
        out[i]=grid.color[i];out[i+9]=grid.agreement[i];out[i+18]=grid.rgb[i];
    }
    out[27]=grid.robust;out[28]=grid.horizontal;out[29]=grid.vertical;
    out[30]=fit.evidence?fit.x:x;out[31]=fit.evidence?fit.y:y;
    out[32]=fit.evidence?fit.side:side;out[33]=int(fit.angle*10000);out[34]=fit.evidence;
    out[35]=fit.solidGrid?1:0;
    for(int i=0;i<9;++i)out[36+i]=fit.adjacent.color[i];
    out[45]=fit.direction;
    out[46]=int(fit.tilt*10000);
    for(int i=0;i<16;i++)out[47+i]=int(fit.corners[i]*16);
    int len=e->GetArrayLength(result);
    e->SetIntArrayRegion(result,0,len>=63?63:(len>=46?46:(len>=36?36:35)),out);
}

#include "patchflow.hpp"
extern "C" JNIEXPORT jint JNICALL API(flow)(JNIEnv* e,jclass,jintArray before,jintArray after,
    jint w,jint h,jfloat x,jfloat y,jfloat span,jfloatArray result){
    if(!pixelsOK(e,before,w,h)||!pixelsOK(e,after,w,h)||!result||e->GetArrayLength(result)<7)return 0;
    auto a=e->GetIntArrayElements(before,nullptr);
    if(!a)return 0;
    auto b=e->GetIntArrayElements(after,nullptr);
    float out[7]{};
    int n=b?cube::flow::measure(a,b,w,h,x,y,span,out):0;
    if(b)e->ReleaseIntArrayElements(after,b,JNI_ABORT);
    e->ReleaseIntArrayElements(before,a,JNI_ABORT);
    e->SetFloatArrayRegion(result,0,7,out);
    return n;
}
extern "C" JNIEXPORT jboolean JNICALL API(lines)(JNIEnv* e,jclass,jintArray pixels,
    jint w,jint h,jfloat x,jfloat y,jfloat span,jfloat roll,jint order,jfloatArray result){
    if(!pixelsOK(e,pixels,w,h)||!result||e->GetArrayLength(result)<5||(order!=2&&order!=3))return false;
    auto p=e->GetIntArrayElements(pixels,nullptr);
    if(!p)return false;
    float out[5]{};
    bool ok=cube::flow::lines(p,w,h,x,y,span,roll,order,out);
    e->ReleaseIntArrayElements(pixels,p,JNI_ABORT);
    e->SetFloatArrayRegion(result,0,5,out);
    return ok;
}

#include "reproject.hpp"
// In/out is [basis(9), centerX, centerY, span, score, hits, conflicts, centers, edges].
extern "C" JNIEXPORT void JNICALL API(registerCube)(JNIEnv* e,jclass,jintArray pix,
    jint w,jint h,jbyteArray state,jfloatArray data){
    if(!pixelsOK(e,pix,w,h)||!state||!data||e->GetArrayLength(state)!=54||
        e->GetArrayLength(data)<17)return;
    jfloat a[17];jbyte labels[54];
    e->GetFloatArrayRegion(data,0,12,a);e->GetByteArrayRegion(state,0,54,labels);
    for(int i=0;i<12;i++)if(!std::isfinite(a[i])||(i<9&&std::abs(a[i])>1.01f))return;
    cube::reproject::Pose pose{{},a[9],a[10],a[11]};
    std::copy(a,a+9,pose.r);
    auto image=e->GetIntArrayElements(pix,nullptr);
    if(!image)return;
    cube::reproject::Fit fit{reinterpret_cast<const uint32_t*>(image),w,h,labels,1.32f*std::min(w,h)};
    auto score=fit.refine(pose);
    e->ReleaseIntArrayElements(pix,image,JNI_ABORT);
    std::copy(pose.r,pose.r+9,a);
    a[9]=pose.x;a[10]=pose.y;a[11]=pose.size;a[12]=score.value;
    a[13]=score.match;a[14]=score.conflict;a[15]=score.centers;a[16]=score.support;
    e->SetFloatArrayRegion(data,0,17,a);
}
