#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
case "$(uname -sm)" in
    "Darwin arm64") arch=arm64 ;;
    "Darwin x86_64") arch=x64 ;;
    *) echo "Requires macOS" >&2; exit 1 ;;
esac
: "${RUNTIME_JDK:?Set RUNTIME_JDK to a native OpenJDK home}"
./build.sh
version=$(cat VERSION)
archive="ProPlantUML-macOS-$arch-$version.zip"
# JDK 21 requires a positive first component in Apple's internal build number.
case "$version" in
    0.*) build_number="1.${version#0.}" ;;
    *) build_number="$version" ;;
esac
mkdir -p build
work=$(mktemp -d build/package.XXXXXXXX)
trap 'rm -rf "$work"' EXIT
mkdir "$work/input"
cp dist/ProPlantUML.jar "$work/input/"
java -Djava.awt.headless=true packaging/Icon.java "$work/Icon.icns"
"$RUNTIME_JDK/bin/jlink" --add-modules java.desktop --strip-debug --no-header-files --no-man-pages --output "$work/runtime"
python3 packaging/bundle_macos.py "$work/runtime"
"$RUNTIME_JDK/bin/jpackage" --type app-image --dest "$work" --name ProPlantUML --app-version "$build_number" \
    --icon "$work/Icon.icns" --input "$work/input" --main-jar ProPlantUML.jar --main-class proplantuml.Main \
    --runtime-image "$work/runtime" --mac-package-identifier org.proplantuml.desktop --java-options "-Xmx512m"
app="$work/ProPlantUML.app"
plist="$app/Contents/Info.plist"
if plutil -extract NSMicrophoneUsageDescription raw "$plist" >/dev/null 2>&1; then
    plutil -remove NSMicrophoneUsageDescription "$plist"
fi
plutil -replace CFBundleShortVersionString -string "$version" "$plist"
codesign --force --sign - "$app"
if plutil -p "$plist" | grep -q NSMicrophoneUsageDescription; then exit 1; fi
codesign --verify --deep --strict "$app"
find "$app" -type f \( -name '*.dylib' -o -name java -o -name ProPlantUML \) -exec otool -L {} + > "$work/deps"
if grep -E '^[[:space:]]+/(opt/|usr/local/|Users/)' "$work/deps"; then
    echo "Unbundled native dependencies" >&2
    exit 1
fi
lipo "$app/Contents/MacOS/ProPlantUML" -verify_arch "$(uname -m)"
cmp dist/ProPlantUML.jar "$app/Contents/app/ProPlantUML.jar"
mkdir "$work/tests"
javac --release 21 -encoding UTF-8 -cp dist/ProPlantUML.jar -d "$work/tests" $(find src/test/java -name '*.java')
runtime="$app/Contents/runtime/Contents/Home"
"$runtime/bin/java" -Djava.awt.headless=true -cp "$app/Contents/app/ProPlantUML.jar:$work/tests" proplantuml.Checks
"$runtime/bin/java" -Djava.awt.headless=true -cp "$app/Contents/app/ProPlantUML.jar:$work/tests" proplantuml.desktop.WindowChecks
ditto -c -k --keepParent --norsrc "$app" "$work/$archive"
cp "$work/$archive" dist/
cp "$work/$archive" "dist/ProPlantUML-macOS-$arch.zip"
# Replace the entire app, keeping the previous version outside the launch path.
if [ -e dist/ProPlantUML.app ]; then
    backup=$(mktemp -d build/previous.XXXXXXXX)
    mv dist/ProPlantUML.app "$backup/"
fi
mv "$app" dist/ProPlantUML.app || {
    if [ -n "${backup:-}" ]; then mv "$backup/ProPlantUML.app" dist/; fi
    exit 1
}
if [ ! -e ProPlantUML.app ] && [ ! -L ProPlantUML.app ]; then
    ln -s dist/ProPlantUML.app ProPlantUML.app
fi
echo "Ready: dist/$archive and dist/ProPlantUML.app"
