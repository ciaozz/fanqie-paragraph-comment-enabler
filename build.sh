#!/bin/sh
set -eu

project_dir=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
build_dir="$project_dir/build"
outputs_dir=${OUTPUT_DIR:-"$project_dir/dist"}
android_sdk=${ANDROID_SDK_ROOT:-${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}}
android_jar=${ANDROID_JAR:-"$android_sdk/platforms/android-36/android.jar"}
build_tools=${ANDROID_BUILD_TOOLS:-"$android_sdk/build-tools/36.0.0"}
java_home=${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}
signing_dir=${SIGNING_DIR:-"$project_dir/.signing"}
keystore=${SIGNING_KEYSTORE:-"$signing_dir/fanqie-paragraph-comment-enabler.keystore"}
keystore_password=${SIGNING_STORE_PASSWORD:-fanqie-paragraph-comment-enabler}
key_alias=${SIGNING_KEY_ALIAS:-fanqie-paragraph-comment-enabler}
key_password=${SIGNING_KEY_PASSWORD:-$keystore_password}
unsigned_apk="$build_dir/fanqie-tablet-xposed-unsigned.apk"
aligned_apk="$build_dir/fanqie-tablet-xposed-aligned.apk"
signed_apk="$outputs_dir/fanqie-paragraph-comment-enabler-2.0.1.apk"

rm -rf "$build_dir"
mkdir -p "$build_dir/stubs" "$build_dir/classes" "$build_dir/dex" "$build_dir/assets" "$outputs_dir" "$signing_dir"

find "$project_dir/stubs" -name '*.java' -print0 |
  xargs -0 "$java_home/bin/javac" -source 8 -target 8 \
    -cp "$android_jar" \
    -d "$build_dir/stubs"

find "$project_dir/src" -name '*.java' -print0 |
  xargs -0 "$java_home/bin/javac" -source 8 -target 8 \
    -cp "$android_jar:$build_dir/stubs" \
    -d "$build_dir/classes"

find "$build_dir/classes" -name '*.class' -print0 |
  xargs -0 "$build_tools/d8" \
    --lib "$android_jar" \
    --classpath "$build_dir/stubs" \
    --min-api 30 \
    --output "$build_dir/dex"

"$build_tools/aapt2" compile --dir "$project_dir/res" -o "$build_dir/resources.zip"
"$build_tools/aapt2" link \
  -I "$android_jar" \
  --manifest "$project_dir/AndroidManifest.xml" \
  --min-sdk-version 30 \
  --target-sdk-version 35 \
  --version-code 8 \
  --version-name 2.0.1 \
  -o "$unsigned_apk" \
  "$build_dir/resources.zip"

cp "$build_dir/dex/classes.dex" "$build_dir/classes.dex"
cp "$project_dir/assets/xposed_init" "$build_dir/assets/xposed_init"
(
  cd "$build_dir"
  zip -q "$unsigned_apk" classes.dex assets/xposed_init
)

"$build_tools/zipalign" -p -f 4 "$unsigned_apk" "$aligned_apk"

if [ ! -f "$keystore" ]; then
  "$java_home/bin/keytool" -genkeypair \
    -keystore "$keystore" \
    -storepass "$keystore_password" \
    -keypass "$key_password" \
    -alias "$key_alias" \
    -keyalg RSA \
    -keysize 4096 \
    -validity 10000 \
    -dname "CN=Fanqie Paragraph Comment Enabler, OU=Local, O=Local Build, L=Local, ST=Local, C=CN"
fi

"$build_tools/apksigner" sign \
  --ks "$keystore" \
  --ks-key-alias "$key_alias" \
  --ks-pass "pass:$keystore_password" \
  --key-pass "pass:$key_password" \
  --out "$signed_apk" \
  "$aligned_apk"

"$build_tools/apksigner" verify --verbose "$signed_apk"
"$project_dir/verify_module.sh" "$signed_apk"
