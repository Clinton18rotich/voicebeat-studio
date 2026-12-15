#!/data/data/com.termux/files/usr/bin/bash
set -e
RUN_ID=$(gh run list --workflow=build.yml --limit 1 --json databaseId --jq '.[0].databaseId')
echo "Fetching artifact from run $RUN_ID ..."
rm -rf "$HOME/kabeat-apk" && mkdir -p "$HOME/kabeat-apk"
gh run download "$RUN_ID" -n kabeat-debug-apk -D "$HOME/kabeat-apk"
APK=$(find "$HOME/kabeat-apk" -name 'app-debug.apk' | head -1)
echo "APK downloaded to: $APK"
cp "$APK" "$HOME/kabeat-debug.apk"
echo "Copied to $HOME/kabeat-debug.apk"
echo "Install via: termux-open $HOME/kabeat-debug.apk"
