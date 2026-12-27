#!/bin/sh
set -eu
cd "$(dirname "$0")/../.."
if [ -n "${JAVA_HOME:-}" ]; then PATH="$JAVA_HOME/bin:$PATH"; fi
sh build.sh --core
work=$(mktemp -d build/confluence.XXXXXXXX)
trap 'rm -rf "$work"' EXIT
find adapters/confluence-common/src -name '*.java' -print | sort > "$work/sources"
mkdir "$work/classes"
repository=${PROPLANTUML_MAVEN_CACHE:-"$HOME/.m2/repository"}
classpath=build/ProPlantUML-core.jar
for module in jackson-core jackson-annotations jackson-databind; do
    dependency="$repository/com/fasterxml/jackson/core/$module/2.19.4/$module-2.19.4.jar"
    test -f "$dependency"
    classpath="$classpath:$dependency"
done
javac --release 21 -encoding UTF-8 -cp "$classpath" -d "$work/classes" @"$work/sources"
java -Djava.awt.headless=true -cp "$classpath:$work/classes" proplantuml.confluence.RepositoryChecks
