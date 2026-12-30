#!/usr/bin/env bash
# Собирает APK без Gradle. Нужны JDK 17+ и Android SDK (build-tools 35.0.1, platforms;android-34).
#   ANDROID_HOME=... KEYSTORE=ключ.p12 KEYSTORE_PASS=пароль VERSION=2 android/build.sh
# SYNC_URL=https://имя.firebasedatabase.app/секретный-путь включает общие данные на два телефона.
# Ключ и SYNC_URL в репозиторий не кладём: им подписываются обновления. VERSION увеличиваем с каждым выпуском.
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_HOME:?}" "${KEYSTORE:?}" "${KEYSTORE_PASS:?}" "${VERSION:?}"
BT="$ANDROID_HOME/build-tools/35.0.1"; JAR="$ANDROID_HOME/platforms/android-34/android.jar"
SYNC_URL="${SYNC_URL:-}"; HOST="$(sed -E "s#^https://([^/]+).*#\1#" <<<"$SYNC_URL")"
rm -rf build; mkdir -p build/{assets,gen,classes,res}
cp -r res/. build/res/
printf '<resources><string name="sync_host" translatable="false">%s</string></resources>' "$HOST" > build/res/values/sync.xml
# Страница та же, что на сайте, только шрифт берётся из приложения.
sed -e 's#https://fonts.googleapis.com[^"]*#fonts.css#' -e "s#const SYNC='';#const SYNC='$SYNC_URL';#" ../index.html > build/assets/index.html
grep -q 'href="fonts.css"' build/assets/index.html
grep -qF "const SYNC='$SYNC_URL'" build/assets/index.html
cp fonts/* build/assets/
"$BT/aapt2" compile --dir build/res -o build/res.zip
"$BT/aapt2" link -I "$JAR" --manifest AndroidManifest.xml -A build/assets --java build/gen \
  --min-sdk-version 26 --target-sdk-version 34 --version-code "$VERSION" --version-name "1.$VERSION" -o build/base.apk build/res.zip
javac -encoding UTF-8 --release 8 -cp "$JAR" -d build/classes $(find java build/gen -name '*.java')
"$BT/d8" --release --min-api 26 --lib "$JAR" --output build $(find build/classes -name '*.class')
(cd build && zip -qj base.apk classes.dex)
"$BT/zipalign" -f 4 build/base.apk build/aligned.apk
KEYSTORE_PASS="$KEYSTORE_PASS" "$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass env:KEYSTORE_PASS --out build/logistika.apk build/aligned.apk
"$BT/apksigner" verify build/logistika.apk && ls -l build/logistika.apk
