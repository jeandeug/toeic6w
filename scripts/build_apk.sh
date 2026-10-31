#!/usr/bin/env bash
# Builds the installable app. Only needed when files under android/ change.
# TOOLS must hold: android.jar (API 30), aapt2 (linux x64), dx-30.0.2.jar, apksigner.jar
# KEYSTORE must be the same key every time, or the phone refuses the update.
set -euo pipefail
cd "$(dirname "$0")/.."
: "${TOOLS:?set TOOLS}" "${KEYSTORE:?set KEYSTORE}"
O=build && rm -rf $O && mkdir -p $O/gen $O/classes $O/dex $O/assets
bash scripts/publish.sh
cp index.html $O/assets/index.html

$TOOLS/aapt2 compile --dir android/res -o $O/res.zip
$TOOLS/aapt2 link -o $O/base.apk -I $TOOLS/android.jar --manifest android/AndroidManifest.xml -R $O/res.zip \
  -A $O/assets --java $O/gen --min-sdk-version 26 --target-sdk-version 34 \
  --version-code "${VERSION_CODE:-2}" --version-name "${VERSION_NAME:-2.0}" --auto-add-overlay
javac -nowarn -Xlint:-options -source 8 -target 8 -encoding UTF-8 -bootclasspath $TOOLS/android.jar \
  -d $O/classes $(find $O/gen -name '*.java') $(find android/java -name '*.java')
java -cp $TOOLS/dx-30.0.2.jar com.android.dx.command.Main --dex --min-sdk-version=26 \
  --output=$O/dex/classes.dex $O/classes
cp $O/base.apk $O/unaligned.apk && (cd $O/dex && zip -q -X ../unaligned.apk classes.dex)
python3 scripts/zipalign.py $O/unaligned.apk $O/aligned.apk
java -jar $TOOLS/apksigner.jar sign --ks "$KEYSTORE" --ks-pass pass:toeic6w --key-pass pass:toeic6w \
  --ks-key-alias toeic6w --min-sdk-version 26 --out $O/toeic6w.apk $O/aligned.apk
java -jar $TOOLS/apksigner.jar verify $O/toeic6w.apk && ls -la $O/toeic6w.apk
