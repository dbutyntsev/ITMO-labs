#!/bin/sh
set -eu
cd "$(dirname "$0")"
ROOT=$(pwd -P)
HTTP_PORT=${1:-24000}
FCGI_PORT=${2:-24001}
for port in "$HTTP_PORT" "$FCGI_PORT"; do
    case "$port" in ''|*[!0-9]*) echo 'Invalid port' >&2; exit 1;; esac
    [ "$port" -ge 1024 ] && [ "$port" -le 65535 ] || exit 1
done
[ "$HTTP_PORT" != "$FCGI_PORT" ] || exit 1
# Не помещаем Java-код и JAR в DocumentRoot.
mkdir -p httpd-root/mutex-dir httpd-root/fcgi-bin httpd-root/fcgi-sockets
: > httpd-root/fcgi-bin/check
# Шаблон кафедры: сохраняем модули Apache, меняем пути и порты.
sed -e "s|/home/studs/sXXXXXX/httpd-root|$ROOT/httpd-root|g" \
    -e "s|/var/www|$ROOT/frontend|g" \
    -e "s|24000|__HTTP_PORT__|g" \
    -e "s|24001|$FCGI_PORT|g" \
    -e "s|__HTTP_PORT__|$HTTP_PORT|g" \
    -e 's|hello-world.jar|check|g' -e 's| -nph||g' \
    -e 's|localhost:|127.0.0.1:|' \
    -e 's|^LoadModule php_module|#LoadModule php_module|' \
    -e 's|^LoadModule autoindex_module|#LoadModule autoindex_module|' \
    -e 's|^    DirectoryIndex index.php index.html|    DirectoryIndex index.html|' \
    httpd-conf-template.conf > httpd-root/httpd.tmp
awk -v root="$ROOT" '
    /^FastCgiExternalServer/ { print "FastCgiIpcDir \"" root "/httpd-root/fcgi-sockets\"" }
    { print }
' httpd-root/httpd.tmp > httpd-root/httpd.conf
rm -f httpd-root/httpd.tmp
printf 'FCGI_PORT=%s\nHTTP_PORT=%s\n' "$FCGI_PORT" "$HTTP_PORT" > httpd-root/ports.env
printf 'Configured HTTP %s, FastCGI %s\n' "$HTTP_PORT" "$FCGI_PORT"
