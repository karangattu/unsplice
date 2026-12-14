cmake_minimum_required(VERSION 3.22.1)
project(unsplice)
add_library(unsplice SHARED native-lib.cpp fingerprint.cpp mp3_analyzer.cpp)
target_compile_options(unsplice PRIVATE -O3)
