#!/usr/bin/env bash
# Build simples sem Maven/Gradle: apenas javac/java (JDK 17+).
# Uso: ./build.sh [compile|test|run|download-driver|clean]
set -euo pipefail
cd "$(dirname "$0")"
JAVAC="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
JAVA="${JAVA_HOME:+$JAVA_HOME/bin/}java"
DRIVER_VERSION="42.7.4"
DRIVER_JAR="lib/postgresql-$DRIVER_VERSION.jar"
MAIN_CLASS="br.com.lucasvieira.assetloan.Main"
TEST_CLASS="br.com.lucasvieira.assetloan.AssetLoanServiceTest"

compile() {
  mkdir -p out/classes
  find src/main/java -name '*.java' > out/sources.txt
  "$JAVAC" -encoding UTF-8 -d out/classes @out/sources.txt
  echo "Compilado em out/classes"
}
case "${1:-compile}" in
  compile) compile ;;
  test)
    compile
    mkdir -p out/test-classes
    find src/test/java -name '*.java' > out/test-sources.txt
    "$JAVAC" -encoding UTF-8 -cp out/classes -d out/test-classes @out/test-sources.txt
    "$JAVA" -cp out/classes:out/test-classes "$TEST_CLASS"
    ;;
  download-driver)
    mkdir -p lib
    # Driver JDBC oficial: org.postgresql:postgresql (Maven Central)
    curl -L -o "$DRIVER_JAR" "https://repo1.maven.org/maven2/org/postgresql/postgresql/$DRIVER_VERSION/postgresql-$DRIVER_VERSION.jar"
    echo "Driver salvo em $DRIVER_JAR"
    ;;
  run)
    compile
    if [ ! -f "$DRIVER_JAR" ]; then
      echo "Driver JDBC nao encontrado. Rode antes: ./build.sh download-driver" >&2; exit 1
    fi
    exec "$JAVA" -cp "out/classes:$DRIVER_JAR" "$MAIN_CLASS"
    ;;
  clean) rm -rf out ;;
  *) echo "Uso: ./build.sh [compile|test|run|download-driver|clean]" >&2; exit 1 ;;
esac
