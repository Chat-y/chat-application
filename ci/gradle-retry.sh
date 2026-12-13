#!/usr/bin/env bash
# Runs a Gradle command, retrying only when the failure is a transient repository or network
# resolution error. A real build or test failure is never retried: it is reported at once.
#
# Why: two runs on a cold runner died before compiling anything with
#   Plugin [id: 'com.google.devtools.ksp', version: '2.0.21-1.0.27'] was not found ...
#   could not resolve plugin artifact
# while other jobs in the same run resolved it fine. That is the plugin portal or the network,
# not this repository, and a retry is the right response. Anything else fails straight through.
#
# Usage: gradle-retry.sh <gradle arguments...>
set -uo pipefail

ATTEMPTS="${GRADLE_RETRY_ATTEMPTS:-3}"
DELAY_SECONDS="${GRADLE_RETRY_DELAY_SECONDS:-20}"
attempt=1

while : ; do
  log="$(mktemp)"
  gradle "$@" 2>&1 | tee "$log"
  status="${PIPESTATUS[0]}"
  if [ "$status" -eq 0 ]; then
    rm -f "$log"
    exit 0
  fi
  if [ "$attempt" -ge "$ATTEMPTS" ]; then
    echo "gradle failed after $attempt attempt(s); not retrying further"
    rm -f "$log"
    exit "$status"
  fi
  if grep -qE "could not resolve plugin artifact|Could not resolve all (files|dependencies)|Could not GET|Could not HEAD|Connection reset|Read timed out|502 Bad Gateway|503 Service Unavailable|429 Too Many Requests" "$log"; then
    echo "transient resolution failure (attempt $attempt of $ATTEMPTS); retrying in ${DELAY_SECONDS}s"
    attempt=$((attempt + 1))
    rm -f "$log"
    sleep "$DELAY_SECONDS"
    continue
  fi
  rm -f "$log"
  exit "$status"
done
