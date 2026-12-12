#!/data/data/com.termux/files/usr/bin/bash
set -e

rm -rf build/obj build/res.zip build/unsigned.apk build/aligned.apk
mkdir -p build/obj

aapt2 compile --dir res -o build/res.zip
aapt2 link -I build/android.jar --manifest AndroidManifest.xml -o build/unsigned.apk build/res.zip 

javac -source 1.8 -target 1.8 -cp build/android.jar -d build/obj $(find src build/obj -name "*.java")
d8  --output build/ $(find build/obj -name "*.class")

zip -j build/unsigned.apk build/classes.dex
zipalign -p 4 build/unsigned.apk build/aligned.apk
apksigner sign --ks build/ink.keystore --ks-pass pass:$PASS --out Ink_v2.0.apk build/aligned.apk

echo "COMPILATO: Ink_v2.0.apk"
