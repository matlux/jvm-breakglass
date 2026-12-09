#!/bin/sh
set -eu
cd "$(dirname "$0")"
if [ ! -f target/runtime-classpath.txt ]; then
  echo 'Build from the repository root first: mvn clean verify' >&2
  exit 1
fi
exec java -cp "target/classes:$(cat target/runtime-classpath.txt)" net.matlux.testserver.SimpleServerExample "$@"
