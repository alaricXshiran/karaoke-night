cmake_minimum_required(VERSION 3.22)
project(micaroki C CXX)
set(CMAKE_CXX_STANDARD 17)
add_library(micaroki SHARED engine.cpp rnnoise/denoise.c rnnoise/rnn.c rnnoise/rnn_data.c
    rnnoise/rnn_reader.c rnnoise/pitch.c rnnoise/kiss_fft.c rnnoise/celt_lpc.c)
target_compile_options(micaroki PRIVATE -O3)
target_link_libraries(micaroki aaudio log m)
