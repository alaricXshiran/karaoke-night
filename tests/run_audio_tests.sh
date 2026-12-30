#!/bin/sh
# Desktop test of the voice filter, limiter, clock-drift handling and delay test.
# Needs gcc, g++, ffmpeg and espeak-ng (Linux or WSL).
set -e
cd "$(dirname "$0")/.."
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
espeak-ng -v en-us -s 120 -w "$T/v.wav" "Twinkle twinkle little star, how I wonder what you are. Up above the world so high, like a diamond in the sky. Then the traveller in the dark thanks you for your tiny spark."
ffmpeg -y -v error -i "$T/v.wav" -ar 48000 -ac 1 -f s16le "$T/v.raw"
ffmpeg -y -v error -f lavfi -i "aevalsrc='0.2*(sin(2*PI*220*t)+sin(2*PI*277.2*t)+sin(2*PI*329.6*t)+0.5*sin(2*PI*440*t)+0.4*sin(2*PI*880*t))*(0.6+0.4*cos(2*PI*2*t))+0.5*sin(2*PI*60*t)*exp(-12*mod(t,0.5))+0.3*(random(0)-0.5)*exp(-30*mod(t+0.25,0.5))':s=48000:d=20" -ar 48000 -ac 1 -f s16le "$T/m.raw"
R=app/src/main/cpp/rnnoise
for f in denoise rnn rnn_data rnn_reader pitch kiss_fft celt_lpc; do gcc -O2 -w -c $R/$f.c -o "$T/$f.o"; done
g++ -std=c++17 -O2 tests/dsp_test.cpp "$T"/*.o -o "$T/test" -lm
"$T/test" "$T/v.raw" "$T/m.raw"
