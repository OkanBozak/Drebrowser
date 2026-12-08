#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")"
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
javac -d "$out" app/src/main/java/tr/com/drebrowser/TabState.java tests/TabStateTest.java app/src/main/java/tr/com/drebrowser/ExtensionPolicy.java tests/ExtensionPolicyTest.java
java -cp "$out" tr.com.drebrowser.TabStateTest
java -cp "$out" tr.com.drebrowser.ExtensionPolicyTest
