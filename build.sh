#!/bin/sh
set -eu
cd "$(dirname "$0")"
if [ -n "${JAVA_HOME:-}" ]; then PATH="$JAVA_HOME/bin:$PATH"; fi
if [ "$(uname -s)" = Linux ]; then export LC_ALL=C.UTF-8; else export LC_ALL=C; fi
mkdir -p build dist
work=$(mktemp -d build/compile.XXXXXXXX)
trap 'rm -rf "$work"' EXIT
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
