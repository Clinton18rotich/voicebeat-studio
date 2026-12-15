#!/data/data/com.termux/files/usr/bin/bash
set -e
RUN_ID=$(gh run list --workflow=build.yml --limit 1 --json databaseId --jq '.[0].databaseId')
echo "Fetching artifact from run $RUN_ID ..."
rm -rf "$HOME/kabeat-apk" && mkdir -p "$HOME/kabeat-apk"
gh run download "$RUN_ID" -n kabeat-debug-apk -D "$HOME/kabeat-apk"
APK=$(find "$HOME/kabeat-apk" -name 'app-debug.apk' | head -1)
cp "$APK" "$HOME/kabeat-debug.apk"
if [ -d "$HOME/storage/downloads" ]; then
  cp "$HOME/kabeat-debug.apk" "$HOME/storage/downloads/kabeat-debug.apk"
  echo "Copied to Downloads: $HOME/storage/downloads/kabeat-debug.apk"
fi
echo "Done! APK: $HOME/kabeat-debug.apk"
