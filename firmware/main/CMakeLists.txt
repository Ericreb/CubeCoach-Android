idf_component_register(SRCS "main.cpp" "../../core/vision.cpp" "../../core/scene.cpp"
                       INCLUDE_DIRS "../../core" REQUIRES esp_timer app_update heap esp_psram)
target_compile_options(${COMPONENT_LIB} PRIVATE -O2)
