#!/bin/sh
set -eu
cd "$(dirname "$0")"
CONF="$(pwd -P)/httpd-root/httpd.conf"
HTTPD=${HTTPD:-/usr/local/sbin/httpd}
case "${1:-}" in
  test) exec "$HTTPD" -f "$CONF" -t ;;
  start|stop|restart) exec "$HTTPD" -f "$CONF" -k "$1" ;;
  *) echo 'Usage: sh apache.sh test|start|stop|restart'; exit 1 ;;
esac
