#!/usr/bin/env bash
set -euo pipefail
mode=${1:?prepare or verify}
dir=${2:?temporary certificate directory}
if [[ "$mode" == prepare ]]; then
  umask 077
  mkdir "$dir"
  cd "$dir"
  openssl req -x509 -newkey rsa:2048 -nodes -keyout ca.key -out ca.pem -days 1 -subj /CN=SundayFixtureCA
  for name in server client other; do
    openssl req -new -newkey rsa:2048 -nodes -keyout "$name.key" -out "$name.csr" -subj "/CN=$name"
    if [[ "$name" == server ]]; then
      printf 'subjectAltName=DNS:localhost,IP:127.0.0.1\nextendedKeyUsage=serverAuth\n' > extensions
    else
      printf 'extendedKeyUsage=clientAuth\n' > extensions
    fi
    openssl x509 -req -in "$name.csr" -CA ca.pem -CAkey ca.key -CAcreateserial -days 1 -extfile extensions -out "$name.pem"
  done
  openssl req -x509 -newkey rsa:2048 -nodes -keyout foreign.key -out foreign.pem -days 1 -subj /CN=ForeignClient
  openssl x509 -in client.pem -outform DER -out client.der
elif [[ "$mode" == verify ]]; then
  url=${3:?TLS listener URL}/access/peer
  cd "$dir"
  opts=(--silent --show-error --max-time 10 --cacert ca.pem)
  body=$(curl "${opts[@]}" --fail --cert client.pem --key client.key "$url")
  python3 -c 'import json,sys; assert json.load(sys.stdin) == {"quantity":2,"note":"orders-device"}' <<<"$body"
  status=$(curl "${opts[@]}" --cert other.pem --key other.key -o /dev/null -w '%{http_code}' "$url")
  [[ "$status" == 401 ]]
  if curl "${opts[@]}" -o /dev/null "$url"; then
    echo 'TLS accepted a connection without a required client certificate' >&2
    exit 1
  fi
  if curl "${opts[@]}" --cert foreign.pem --key foreign.key -o /dev/null "$url"; then
    echo 'TLS accepted a client certificate from outside the trust roots' >&2
    exit 1
  fi
  echo 'Verified mapped and unmapped peers, mandatory certificates and CA verification'
else
  exit 2
fi
