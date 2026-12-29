cmake_minimum_required(VERSION 3.22)
project(picowhisper C CXX)

set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
foreach(opt WHISPER_BUILD_TESTS WHISPER_BUILD_EXAMPLES WHISPER_BUILD_SERVER GGML_OPENMP GGML_NATIVE GGML_LLAMAFILE)
  set(${opt} OFF CACHE BOOL "" FORCE)
endforeach()
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

add_subdirectory(${WHISPER_DIR} whisper EXCLUDE_FROM_ALL)
add_library(picowhisper SHARED jni.cpp)
target_link_libraries(picowhisper PRIVATE whisper log)
target_link_options(picowhisper PRIVATE "-Wl,-z,max-page-size=16384" "-Wl,--exclude-libs,ALL")
