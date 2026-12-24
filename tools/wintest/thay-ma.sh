#!/bin/bash
# Biên dịch mã hiện tại và lấy VLC hiện tại, thay vào bản PlayerM đã giải nén: thử bản sửa mà chưa dựng (HANDOFF mục 48f, 50).
set -e
git clone -q --depth 1 --branch v2.0.4 --filter=blob:none --sparse https://github.com/k2-fsa/sherpa-onnx build/sherpa-java
git -C build/sherpa-java sparse-checkout set sherpa-onnx/java-api
gradle jar --console=plain -q
cp "$(ls build/libs/*.jar | head -1)" "$(ls PlayerM/app/PlayerM-*.jar | head -1)"
pwsh -NoProfile -File tools/vlc/prepare.ps1
rm -rf PlayerM/app/resources/vlc
cp -r build/vlc-staging/vlc PlayerM/app/resources/vlc
ls PlayerM/app/resources/vlc
