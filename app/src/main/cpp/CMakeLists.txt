cmake_minimum_required(VERSION 3.22.1)
project("wtm_audio" LANGUAGES C)

add_library(wtm_audio SHARED
    wtm_audio_jni.c
)

target_compile_options(wtm_audio PRIVATE
    -O3
    -fomit-frame-pointer
    -Wno-unused-function
    -Wno-unused-variable
    -Wno-sign-compare
)

find_library(log-lib log)

target_link_libraries(wtm_audio
    m
    ${log-lib}
)
