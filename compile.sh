#!/bin/bash
set -eu
M=app/src/main
if [ -d out/classes ]; then find out/classes -type f -name "*.class" -delete; fi
mkdir -p out/classes out/dex
sed 's/<manifest /<manifest package="local.pin.collector" /' $M/AndroidManifest.xml > out/AndroidManifest.xml
"$B/aapt2" compile --dir $M/res -o out/res.zip
"$B/aapt2" link -o out/base.apk -I "$A" --manifest out/AndroidManifest.xml --min-sdk-version 29 --target-sdk-version 35 --version-code 2 --version-name 0.2.0-alpha -A $M/assets out/res.zip
java com.sun.tools.javac.Main -encoding UTF-8 -source 8 -target 8 -bootclasspath "$A:$B/core-lambda-stubs.jar" -d out/classes $(find $M/java -name '*.java')
"$B/d8" --lib "$A" --min-api 29 --output out/dex $(find out/classes -name '*.class')
(cd out/dex && zip -q ../base.apk classes*.dex)
"$B/zipalign" -f 4 out/base.apk out/aligned.apk
"$B/apksigner" sign --ks "$KEY" --ks-pass env:PASS --out out/PinCollector.apk out/aligned.apk
"$B/apksigner" verify --verbose out/PinCollector.apk
