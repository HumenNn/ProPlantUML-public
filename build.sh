#!/bin/sh
set -eu
cd "$(dirname "$0")"
if [ -n "${JAVA_HOME:-}" ]; then PATH="$JAVA_HOME/bin:$PATH"; fi
if [ "$(uname -s)" = Linux ]; then export LC_ALL=C.UTF-8; else export LC_ALL=C; fi
mkdir -p build dist
work=$(mktemp -d build/compile.XXXXXXXX)
trap 'rm -rf "$work"' EXIT
mkdir "$work/core" "$work/core-tests"
for component in activity core engine layout; do
    find "src/main/java/proplantuml/$component" -name '*.java' -print
done > "$work/core.list"
for component in Painter Theme Symbols Notation Svg; do
    printf 'src/main/java/proplantuml/desktop/%s.java\n' "$component"
done >> "$work/core.list"
javac --release 21 -encoding UTF-8 -d "$work/core" @"$work/core.list"
javac --release 21 -encoding UTF-8 -cp "$work/core" -d "$work/core-tests" src/test/java/proplantuml/engine/CoreChecks.java
java -Djava.awt.headless=true -cp "$work/core:$work/core-tests" proplantuml.engine.CoreChecks
jar --create --date=2025-01-01T00:00:00Z --file "$work/ProPlantUML-core.jar" -C "$work/core" . LICENSE NOTICE
jdeps --print-module-deps "$work/ProPlantUML-core.jar"
cp "$work/ProPlantUML-core.jar" build/ProPlantUML-core.jar
if [ "${1:-}" = --core ]; then exit 0; fi
mkdir "$work/main" "$work/tests"
find src/main/java -name '*.java' -print | sort > "$work/main.list"
find src/test/java -name '*.java' -print | sort > "$work/tests.list"
javac --release 21 -encoding UTF-8 -d "$work/main" @"$work/main.list"
javac --release 21 -encoding UTF-8 -cp "$work/main" -d "$work/tests" @"$work/tests.list"
java -Djava.awt.headless=true -cp "$work/main:$work/tests" proplantuml.Checks
java -Djava.awt.headless=true -cp "$work/main:$work/tests" proplantuml.desktop.WindowChecks
jar --create --date=2025-01-01T00:00:00Z --file "$work/ProPlantUML.jar" --main-class proplantuml.Main -C "$work/main" . LICENSE NOTICE
jdeps --print-module-deps "$work/ProPlantUML.jar"
cp "$work/ProPlantUML.jar" dist/ProPlantUML.jar
echo "Ready: dist/ProPlantUML.jar"
