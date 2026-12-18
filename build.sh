#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
export JAVA_HOME=$(/usr/libexec/java_home -v 17)
sdk=${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}
tools="$sdk/build-tools/37.0.0"
platform="$sdk/platforms/android-37.0/android.jar"
export PATH="$JAVA_HOME/bin:$tools:$PATH"
mkdir -p build/classes
find build/classes -type f -name '*.class' -delete
aapt2 compile --dir res -o build/resources.zip
aapt2 link -I "$platform" --manifest AndroidManifest.xml --java build \
    -o build/resources.apk build/resources.zip
javac --release 17 -classpath "$platform" -d build/classes \
    build/local/btrestore/R.java MainActivity.java CallMonitor.java
jar cf build/app.jar -C build/classes .
"$sdk/cmdline-tools/latest/bin/d8" --release --lib "$platform" --min-api 36 --output build build/app.jar
(cd build && zip -q resources.apk classes.dex)
zipalign -f 4 build/resources.apk build/aligned.apk

umask 077
key="$HOME/.android/btrestore"
mkdir -p "$key"
if [[ ! -f "$key/app.p12" ]]; then
    openssl rand -hex 32 > "$key/password"
    keytool -genkeypair -keystore "$key/app.p12" -storepass:file "$key/password" \
        -alias restore -dname "CN=BT Restore" -keyalg RSA -keysize 3072 -validity 10000
fi
apksigner sign --ks "$key/app.p12" --ks-pass "file:$key/password" \
    --v4-signing-enabled false --out BT-Restore.apk build/aligned.apk
apksigner verify --verbose BT-Restore.apk
