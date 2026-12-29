#!/usr/bin/env bash
# Create missing local credentials and the Auth signing key.
set -euo pipefail
cd "$(dirname "$0")"
umask 077
mkdir -p .local

touch .env
chmod 600 .env
add() { grep -q "^$1=" .env || printf '\n%s=%s\n' "$1" "$2" >>.env; }
for key in POSTGRES_PASSWORD AUTH_DB_PASSWORD REDIS_AUTH_PASSWORD REDIS_READER_PASSWORD RABBITMQ_PASSWORD; do
  add "$key" "$(openssl rand -hex 24)"
done
add RABBITMQ_USER dukkaebi

if [[ ! -s .local/jwt.key ]]; then
  openssl genrsa 3072 2>/dev/null | openssl pkcs8 -topk8 -nocrypt -outform DER |
    openssl base64 -A >.local/jwt.tmp
  mv .local/jwt.tmp .local/jwt.key
fi

echo 'Ready. Next: docker compose up -d --wait'
