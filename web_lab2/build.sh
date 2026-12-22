#!/bin/sh
set -eu
cd "$(dirname "$0")"
mkdir -p backend/build
javac -encoding UTF-8 --release 11 -cp backend/fastcgi-lib.jar -d backend/build backend/Main.java
