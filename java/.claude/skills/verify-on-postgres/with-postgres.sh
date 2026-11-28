#!/bin/sh
# usage: with-postgres.sh <command...>   Runs the command against a throwaway PostgreSQL. Deletes nothing.
set -eu
[ $# -gt 0 ] || { echo "usage: $0 <command...>" >&2; exit 2; }
port="${PG_PORT:-54329}"
mkdir -p target
dir="$(cd "$(mktemp -d target/pg.XXXXXX)" && pwd)"
initdb -D "$dir/data" -U check --auth=trust >"$dir/init.log" 2>&1
LC_ALL=C pg_ctl -D "$dir/data" -o "-c listen_addresses=127.0.0.1 -p $port -k $dir" -l "$dir/server.log" -w start >/dev/null
trap 'pg_ctl -D "$dir/data" -w stop >/dev/null' EXIT
SPRING_DATASOURCE_URL="jdbc:postgresql://127.0.0.1:$port/postgres" SPRING_DATASOURCE_USERNAME=check "$@"
