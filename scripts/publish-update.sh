#!/bin/sh
# ينشر نسخة جديدة: بيبني نسخة موقّعة، بيرفعها على السيرفر (لحتى التطبيقات المنزّلة تشوف «تحديث»)،
# وبيعمل Release على GitHub. قبل ما تشغّله: كبّر versionCode و versionName بـ app/build.gradle.kts.
set -e
cd "$(dirname "$0")/.."
./gradlew -q assembleRelease
APK=app/build/outputs/apk/release/app-release.apk
CODE=$(grep -o 'versionCode = [0-9]*' app/build.gradle.kts | grep -o '[0-9]*')
NAME=$(grep -o 'versionName = "[^"]*"' app/build.gradle.kts | cut -d'"' -f2)
echo "Publishing Nudge $NAME ($CODE)"
cd server
npx wrangler kv key put --binding REMINDERS --remote app:apk --path "../$APK"
npx wrangler kv key put --binding REMINDERS --remote app:latest "{\"versionCode\":$CODE,\"versionName\":\"$NAME\",\"apk\":\"/app/nudge.apk\"}"
cd ..
# منتأكد إنو السيرفر صار عم يعطي النسخة الجديدة، وإلا منوقف قبل GitHub
SERVER=$(grep -o 'https://[a-z0-9.-]*workers.dev' app/build.gradle.kts | head -1)
# Cloudflare KV بياخد شوية ثواني (لحد دقيقة) لحتى يبيّن الجديد، فمنستنى لحد دقيقتين
for i in $(seq 1 24); do
  LIVE=$(curl -s "$SERVER/app/latest" | grep -o '"versionCode":[0-9]*' | grep -o '[0-9]*')
  [ "$LIVE" = "$CODE" ] && break
  sleep 5
done
if [ "$LIVE" != "$CODE" ]; then echo "ERROR: the server still serves versionCode $LIVE, not $CODE. Nothing published on GitHub."; exit 1; fi
cp "$APK" "/tmp/Nudge-v$NAME.apk"
gh release create "v$NAME" "/tmp/Nudge-v$NAME.apk" --title "Nudge $NAME" --notes "${NOTES:-Nudge $NAME}"
echo "Done."
