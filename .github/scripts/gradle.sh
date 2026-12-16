#!/usr/bin/env bash
# Runs ./gradlew (from android/) with the given arguments. If the build fails only because a
# dependency could not be downloaded (network trouble between GitHub's runner and Google's
# Maven or Maven Central), it waits and tries again, up to 3 times in all. Anything else fails
# at once: a compile error, a failed test, and above all a failed checksum check, which is the
# signal that a download may have been tampered with and must never be retried away.
set -u
log=$(mktemp)
refresh=() # on a retry, ask the servers again instead of trusting Gradle's cached "not found"
net='Could not (resolve|GET|HEAD|download)|was not found in any of the following sources|Read timed out|Connect timed out|Connection reset|Remote host terminated|Received status code (429|5[0-9][0-9])'
for attempt in 1 2 3; do
  # Gradle's own retries for a timeout or a server error, a little more patient than default.
  ./gradlew -Dorg.gradle.internal.repository.max.retries=5 \
    -Dorg.gradle.internal.repository.initial.backoff=1000 "${refresh[@]}" "$@" 2>&1 | tee "$log"
  rc=${PIPESTATUS[0]}
  [ "$rc" -eq 0 ] && exit 0
  grep -q "Dependency verification failed" "$log" && exit "$rc"
  grep -qE "$net" "$log" || exit "$rc"
  [ "$attempt" -lt 3 ] || break
  echo "::warning::Gradle could not download a dependency (network), trying again in 30 s"
  sleep 30
  refresh=(--refresh-dependencies)
done
exit "$rc"
