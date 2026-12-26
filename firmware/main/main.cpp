// Optional ESP-IDF timing probe for an N16R8, not camera firmware.
// It does not connect to Wi-Fi. The image and tracker are allocated separately.
#include "vision.hpp"
#include "scene.hpp"
#include "esp_timer.h"
#include "esp_heap_caps.h"
#include "esp_ota_ops.h"
#include "freertos/FreeRTOS.h"
#include "freertos/task.h"
#include <new>
#include <stdio.h>

namespace {
constexpr int sampleCount=60;
bool measure(cube::Tracker& tracker,uint32_t* frame,int order,bool local){
    unsigned usec[sampleCount];
    unsigned correct=0;
    tracker.reset();
    for(int i=0;i<sampleCount+4;++i){
        // Include a small displacement but keep the real-time cost of the
        // generator outside the measured interval. No sensor or display I/O.
        cube::scene(frame,320,240,order,142+(i%30),122,127,-.06f,false);
        if(!local)tracker.reset();
        int64_t start=esp_timer_get_time();
        auto result=tracker.push(frame,320,240,order);
        unsigned elapsed=static_cast<unsigned>(esp_timer_get_time()-start);
        if(i>=4){
            usec[i-4]=elapsed;
            constexpr uint8_t expected[]={1,6,4,5,3,1,2,5,6};
            if(result.face.score && cube::compare(expected,result.face.cells,order)==cube::Same) ++correct;
        }
        vTaskDelay(1);
    }
    for(int i=1;i<sampleCount;++i){
        unsigned key=usec[i];int j=i;
        while(j>0 && usec[j-1]>key){usec[j]=usec[j-1];--j;}
        usec[j]=key;
    }
    printf("n=%d mode=%s correct=%u/%d p50_us=%u p95_us=%u\n", order,local?"local":"full",
           correct,sampleCount,usec[29],usec[56]);
    return correct==sampleCount;
}
}
extern "C" void app_main(){
    esp_ota_img_states_t state=ESP_OTA_IMG_UNDEFINED;
    const auto running=esp_ota_get_running_partition();
    const bool probation=running && esp_ota_get_state_partition(running,&state)==ESP_OK &&
                         state==ESP_OTA_IMG_PENDING_VERIFY;
    auto frame=static_cast<uint32_t*>(heap_caps_malloc(320*240*sizeof(uint32_t),MALLOC_CAP_SPIRAM|MALLOC_CAP_8BIT));
    auto memory=heap_caps_malloc(sizeof(cube::Tracker),MALLOC_CAP_INTERNAL|MALLOC_CAP_8BIT);
    bool ok=frame && memory;
    printf("CubeCoach core only, tracker=%u bytes, frame=307200 bytes\n",unsigned(sizeof(cube::Tracker)));
    if(ok){
        auto tracker=new(memory) cube::Tracker();
        for(int n=2;n<=3;++n) {
            ok=measure(*tracker,frame,n,false) && ok;
            ok=measure(*tracker,frame,n,true) && ok;
        }
        tracker->~Tracker();
    }else printf("Allocation failed. Verify PSRAM and target settings.\n");
    heap_caps_free(frame);heap_caps_free(memory);
    if(probation){
        if(ok)ESP_ERROR_CHECK(esp_ota_mark_app_valid_cancel_rollback());
        else ESP_ERROR_CHECK(esp_ota_mark_app_invalid_rollback_and_reboot());
    }
    printf("Probe %s\n",ok?"PASS":"FAIL");
}
