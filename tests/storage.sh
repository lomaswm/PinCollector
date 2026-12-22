#!/bin/bash
set -eu
mkdir -p out/check
cat >out/check/AndroidManifest.xml <<'XML'
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="local.pin.check"><application android:label="Storage check"/><instrumentation android:name="local.pin.StorageCheck" android:targetPackage="local.pin.collector"/></manifest>
XML
java com.sun.tools.javac.Main -source 8 -target 8 -bootclasspath "$A:$B/core-lambda-stubs.jar" -cp out/classes -d out/check tests/StorageCheck.java
"$B/d8" --lib "$A" --classpath out/classes --min-api 29 --output out/check out/check/local/pin/StorageCheck.class
"$B/aapt2" link -I "$A" --manifest out/check/AndroidManifest.xml --min-sdk-version 29 --target-sdk-version 35 -o out/check/check.apk
(cd out/check && zip -q check.apk classes.dex)
"$B/apksigner" sign --ks "$KEY" --ks-pass env:PASS out/check/check.apk
