#!/usr/bin/env bash
# The default build has neither SMS permissions nor the radio implementation.
set -euo pipefail
cd "$(dirname "$0")"
mode=${1:-preview}
case "$mode" in preview|device|test) ;; *) echo 'Usage: ./build.sh [preview|device|test]' >&2; exit 2 ;; esac
if [[ -z "${JAVA_HOME:-}" && -d "/Applications/Android Studio.app/Contents/jbr/Contents/Home" ]]; then
  export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
fi
if [[ -n "${JAVA_HOME:-}" ]]; then export PATH="$JAVA_HOME/bin:$PATH"; fi
out="$PWD/build"
work=$(mktemp -d "${TMPDIR:-/tmp}/tsubame.XXXXXXXX")
trap 'rm -rf "$work"' EXIT
mkdir -p "$work"/{classes,generated,dex} "$out"
src=app/src
package=com.github.biphqq3j.gara_sms
base=${package//.//}
if [[ $mode == test ]]; then
  javac --release 8 -Xlint:-options -encoding UTF-8 -d "$work/classes" "$src/main/java/$base"/core/*.java "$src/test/java/$base"/*.java
  java -ea -cp "$work/classes" "$package.Tests"
  exit
fi

sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
bt="$sdk/build-tools/${BUILD_TOOLS:-36.0.0}"
api="$sdk/platforms/${PLATFORM:-android-37.0}/android.jar"
if [[ ! -x $bt/aapt2 || ! -f $api ]]; then
  echo "Check ANDROID_HOME, BUILD_TOOLS and PLATFORM. Expected $bt/aapt2 and $api." >&2
  exit 1
fi
apk="$out/tsubame-$mode.apk"
app_id="$package"
if [[ $mode == preview ]]; then app_id="$package.preview"; fi
mkdir "$work/assets"
cp LICENSE "$work/assets/LICENSE"
"$bt/aapt2" compile --dir "$src/main/res" -o "$work/main.zip"
inputs=("$work/main.zip")
if [[ -d "$src/$mode/res" ]]; then
  "$bt/aapt2" compile --dir "$src/$mode/res" -o "$work/variant.zip"
  inputs+=(-R "$work/variant.zip" --auto-add-overlay)
fi
"$bt/aapt2" link -I "$api" --manifest "$src/$mode/AndroidManifest.xml" \
  -A "$work/assets" --custom-package "$package" --java "$work/generated" \
  --min-sdk-version 22 --target-sdk-version 34 --version-code 3 --version-name 1.1.1 \
  -o "$work/raw.apk" "${inputs[@]}"
find "$src/main/java" "$src/$mode/java" -name '*.java' > "$work/files"
javac -encoding UTF-8 -source 8 -target 8 -Xlint:-options -bootclasspath "$bt/core-lambda-stubs.jar:$api" \
  -d "$work/classes" "$work/generated/$base/R.java" @"$work/files"
jar cf "$work/classes.jar" -C "$work/classes" .
"$bt/d8" --release --min-api 22 --lib "$api" --output "$work/dex" "$work/classes.jar"
(cd "$work/dex" && zip -q "$work/raw.apk" classes.dex)
"$bt/zipalign" -f 4 "$work/raw.apk" "$work/aligned.apk"

# Keep a stable, private install key for local updates. Never distribute this directory.
umask 077
mkdir -p private
key=private/install.p12
password=private/password
if [[ ! -e "$key" ]]; then
  openssl rand -hex 24 > "$password"
  keytool -genkeypair -storetype PKCS12 -keystore "$key" -alias tsubame \
    -dname 'CN=Tsubame Local' -keyalg RSA -keysize 3072 -validity 12000 -storepass:file "$password"
fi
"$bt/apksigner" sign --ks "$key" --ks-pass "file:$password" --v4-signing-enabled false --out "$apk" "$work/aligned.apk"
"$bt/apksigner" verify --verbose --min-sdk-version 22 "$apk"
unzip -p "$apk" assets/LICENSE | cmp - LICENSE
"$bt/aapt2" dump badging "$apk" > "$work/badging"
if ! grep -Fq "package: name='$app_id'" "$work/badging"; then
  echo "Expected APK ID $app_id" >&2; exit 1
fi
echo "Verified $app_id and assets/LICENSE"
if [[ $mode == preview ]]; then
  "$bt/aapt2" dump permissions "$apk" > "$work/permissions"
  unzip -p "$apk" classes.dex | strings > "$work/symbols"
  if grep -E 'SMS|MMS|WAP_PUSH' "$work/permissions" || grep -E '^send(Text|MultipartText|Data)Message$' "$work/symbols"; then
    echo "Unexpected SMS capability in preview" >&2; exit 1
  fi
fi
echo "$apk"
