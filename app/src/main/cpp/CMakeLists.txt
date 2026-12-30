cmake_minimum_required(VERSION 3.22)
project(kareoki C CXX)
set(CMAKE_CXX_STANDARD 17)
add_library(kareoki SHARED engine.cpp rnnoise/denoise.c rnnoise/rnn.c rnnoise/rnn_data.c
    rnnoise/rnn_reader.c rnnoise/pitch.c rnnoise/kiss_fft.c rnnoise/celt_lpc.c)
target_compile_options(kareoki PRIVATE -O3)
target_link_libraries(kareoki aaudio log m)
