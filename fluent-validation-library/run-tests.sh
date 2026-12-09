#!/bin/sh
set -eu
BUILD_DIR="${TMPDIR:-/tmp}/fluent-validation-test-classes"
rm -rf "$BUILD_DIR"
mkdir -p "$BUILD_DIR"
javac --release 8 -Xlint:-options -d "$BUILD_DIR" \
  src/main/java/dev/fluentvalidation/ValidationFramework.java \
  src/test/java/dev/fluentvalidation/ValidationFrameworkTest.java
java -cp "$BUILD_DIR" dev.fluentvalidation.ValidationFrameworkTest
