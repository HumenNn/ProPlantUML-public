#!/bin/sh
set -eu
cd "$(dirname "$0")/../.."
if [ -n "${JAVA_HOME:-}" ]; then PATH="$JAVA_HOME/bin:$PATH"; fi
repository=${PROPLANTUML_MAVEN_CACHE:-"$HOME/.m2/repository"}
classpath=build/ProPlantUML-core.jar:build/ProPlantUML-confluence-sandbox.jar
for module in jackson-core jackson-annotations jackson-databind; do
    dependency="$repository/com/fasterxml/jackson/core/$module/2.19.4/$module-2.19.4.jar"
    test -f "$dependency"
    classpath="$classpath:$dependency"
done
exec java -Djava.awt.headless=true -cp "$classpath" proplantuml.sandbox.MacroHost "${1:-build/confluence-sandbox-data}" "${2:-8092}" adapters/confluence-sandbox/public
