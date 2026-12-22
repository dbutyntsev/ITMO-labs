#!/bin/sh
set -eu
cd "$(dirname "$0")"
. ./httpd-root/ports.env
exec java -DFCGI_PORT="$FCGI_PORT" -cp backend/build:backend/fastcgi-lib.jar Main
