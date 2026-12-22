#!/usr/bin/env bash
# Starts a throwaway Postgres with podman, runs the server against it and checks every route.
set -u
cd "$(dirname "$0")"
podman run --rm -d --name daybook-test-db -e POSTGRES_PASSWORD=test -p 127.0.0.1:55432:5432 docker.io/library/postgres:17-alpine >/dev/null || exit 1
trap 'kill $server 2>/dev/null; podman stop daybook-test-db >/dev/null' EXIT
until podman exec daybook-test-db pg_isready -h 127.0.0.1 -q; do sleep 1; done
cargo build -q --example local || exit 1
DATABASE_URL=postgres://postgres:test@127.0.0.1:55432/postgres SIGNUP_CODE=letmein DAILY_AI_LIMIT=2 ./target/debug/examples/local >/dev/null &
server=$!
sleep 2
U=http://127.0.0.1:8787; fails=0
check() { if [ "$2" = "$3" ]; then echo "ok   $1"; else echo "FAIL $1: expected $2 got $3"; fails=1; fi; }
code() { curl -s -o /dev/null -w '%{http_code}' "$@"; }
J='Content-Type: application/json'
who='{"email":"a@example.com","password":"correct horse","code":"letmein"}'
check health 200 "$(code $U/health)"
check "wrong invite" 403 "$(code -H "$J" -d '{"email":"a@example.com","password":"correct horse","code":"x"}' $U/v1/signup)"
check "short password" 400 "$(code -H "$J" -d '{"email":"a@example.com","password":"x","code":"letmein"}' $U/v1/signup)"
a=$(curl -s -H "$J" -d "$who" $U/v1/signup | jq -r .token)
check "signup gives a token" 43 "${#a}"
check "username without @" 200 "$(code -H "$J" -d '{"email":"owner","password":"correct horse","code":"letmein"}' $U/v1/signup)"
check "name with a space" 400 "$(code -H "$J" -d '{"email":"a b","password":"correct horse","code":"letmein"}' $U/v1/signup)"
check "duplicate email" 409 "$(code -H "$J" -d "$who" $U/v1/signup)"
check "wrong password" 401 "$(code -H "$J" -d '{"email":"a@example.com","password":"nope nope"}' $U/v1/login)"
check "right password" 200 "$(code -H "$J" -d "$who" $U/v1/login)"
check "no token" 401 "$(code $U/v1/backup)"
A="Authorization: Bearer $a"
check "no backup yet" 204 "$(code -H "$A" $U/v1/backup)"
check "rubbish backup" 400 "$(code -X PUT -H "$A" -d 'hello' $U/v1/backup)"
check "save backup" 200 "$(code -X PUT -H "$A" -d '{"entries":[],"mark":"mine"}' $U/v1/backup)"
check "read backup" mine "$(curl -s -H "$A" $U/v1/backup | jq -r .mark)"
check "save zipped backup" 200 "$(printf '{"entries":[],"mark":"zipped"}' | gzip | code -X PUT -H "$A" -H 'Content-Encoding: gzip' --data-binary @- $U/v1/backup)"
check "read zipped backup" zipped "$(curl -s --compressed -H "$A" $U/v1/backup | jq -r .mark)"
b=$(curl -s -H "$J" -d '{"email":"b@example.com","password":"another pass","code":"letmein"}' $U/v1/signup | jq -r .token)
check "other user sees nothing" 204 "$(code -H "Authorization: Bearer $b" $U/v1/backup)"
n='{"note":"x","now":"2026-12-22 10:00"}'
check "ai without provider" 502 "$(code -H "$A" -H "$J" -d "$n" $U/v1/ai/file)"
code -H "$A" -H "$J" -d "$n" $U/v1/ai/file >/dev/null
check "ai daily limit" 429 "$(code -H "$A" -H "$J" -d "$n" $U/v1/ai/file)"
check logout 200 "$(code -X POST -H "$A" $U/v1/logout)"
check "token dead after logout" 401 "$(code -H "$A" $U/v1/backup)"
check "delete account" 200 "$(code -X DELETE -H "Authorization: Bearer $b" $U/v1/account)"
check "deleted token dead" 401 "$(code -H "Authorization: Bearer $b" $U/v1/backup)"
for i in $(seq 10); do code -H "$J" -d '{"email":"a@example.com","password":"nope nope"}' $U/v1/login >/dev/null; done
check "locked after ten tries" 429 "$(code -H "$J" -d "$who" $U/v1/login)"
exit $fails
