#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
./build.sh
work=$(mktemp -d build/windows.XXXXXXXX)
trap 'rm -rf "$work"' EXIT
mkdir "$work/tests"
cp dist/ProPlantUML.jar packaging/windows/* "$work/"
cp -R examples "$work/"
javac --release 21 -encoding UTF-8 -cp dist/ProPlantUML.jar -d "$work/tests" $(find src/test/java -name '*.java')
(
    cd "$work"
    mkdir build
    for test in proplantuml.Checks proplantuml.desktop.WindowChecks; do
        java -Djava.awt.headless=true -cp 'ProPlantUML.jar:tests' "$test"
    done
    zip -Xqr Windows-Java21.zip ProPlantUML.jar *.cmd README.txt tests examples -x '*/.DS_Store'
)
cp "$work/Windows-Java21.zip" dist/ProPlantUML-Windows-Java21.zip
echo "Ready: dist/ProPlantUML-Windows-Java21.zip"
