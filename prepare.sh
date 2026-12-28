#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
base=https://github.com/k2-fsa/sherpa-onnx/releases/download
mkdir -p app/libs app/src/main/assets/{kokoro,zipvoice} app/src/main/java/sonic
fetch() {
  curl -fsSL --retry 4 "$base/$1" -o "$2"
  echo "$3  $2" | sha256sum -c -
}
fetch v1.12.35/sherpa-onnx-1.12.35.aar app/libs/sherpa.aar 43cfb818461da559016bd10647c95192f4683c02792b9d9116aba30e2324858e
curl -fsSL --retry 4 https://raw.githubusercontent.com/waywardgeek/sonic/b93885dcb70aae50c6f76b0fe4e0868f029a077e/Sonic.java -o app/src/main/java/sonic/Sonic.java
fetch tts-models/kokoro-int8-en-v0_19.tar.bz2 kokoro.tar.bz2 c9f0dd393615805b0bab050c340834d5e684e732aec91c0e860cd30e982c08bd
fetch tts-models/sherpa-onnx-zipvoice-distill-int8-zh-en-emilia.tar.bz2 zipvoice.tar.bz2 77219c8b40f4ee8d73a7f902305ff6c1128ef9b54461c41b4ca6ed890b6c2803
fetch vocoder-models/vocos_24khz.onnx app/src/main/assets/zipvoice/vocos.onnx bcb3b970e384161c4d634f0bb9e999ff1c471b34c9bc0b1049a5014065ed3cc0
for name in kokoro zipvoice; do
  dir=app/src/main/assets/$name
  tar -xjf "$name.tar.bz2" --strip-components=1 -C "$dir"
  ls -lh "$dir"
  find "$dir" -name '*.wav' -delete
done
curl -fsSL --retry 4 https://repo.maven.apache.org/maven2/net/qiujuer/lame/lame/1.0.0/lame-1.0.0.aar -o app/libs/lame.aar
unzip -o app/libs/lame.aar 'jni/*/*.so' -d app/libs
mkdir -p app/src/main/jniLibs
cp -r app/libs/jni/* app/src/main/jniLibs/
curl -fsSL --retry 4 "$base/asr-models/sherpa-onnx-whisper-tiny.en.tar.bz2" -o check.tar.bz2
sha256sum check.tar.bz2
mkdir -p app/src/main/assets/check
tar -xjf check.tar.bz2 --strip-components=1 -C app/src/main/assets/check --wildcards '*/tiny.en-encoder.int8.onnx' '*/tiny.en-decoder.int8.onnx' '*/tiny.en-tokens.txt'
mkdir -p app/src/main/assets/speaker app/src/androidTest/assets
fetch speaker-recongition-models/3dspeaker_speech_campplus_sv_en_voxceleb_16k.onnx app/src/main/assets/speaker/camp.onnx 98daf9bcf1c8abf3db374fec4c27a5eda7c58705bb3f180d057b085a72a88bb5
# Kyutai's public example voices are only packaged in the instrumentation APK.
for source in alba-mackenna/casual voice-donations/Selfie; do
  curl -fsSL --retry 3 "https://huggingface.co/kyutai/tts-voices/resolve/main/$source.wav" -o "app/src/androidTest/assets/${source##*/}.wav"
done
cd app/src/main/assets
test -d kokoro/espeak-ng-data
test -s kokoro/voices.bin
test -s kokoro/tokens.txt
test -s zipvoice/decoder.int8.onnx
mv kokoro/*.onnx kokoro/voice.onnx
for pack in kokoro zipvoice check speaker; do
  (cd "$pack" && zip -q -r -1 "../$pack.zip" .)
  mv "$pack" "../../../libs/$pack-$(date +%s)"
done
