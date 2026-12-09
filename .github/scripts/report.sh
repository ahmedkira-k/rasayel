#!/usr/bin/env bash
# Publish the result + tail of the log of a CI job to the `ci-status` branch,
# so the build can be followed (and fixed) with plain git, no web UI needed.
#   report.sh <job-name> <success|failure> <logfile>
set -u
name=$1; status=$2; log=${3:-/dev/null}
[ -f "$log" ] && log="$(cd "$(dirname "$log")" && pwd)/$(basename "$log")"
url="https://x-access-token:${GH_TOKEN}@github.com/${GITHUB_REPOSITORY}.git"
for attempt in 1 2 3 4 5; do
  dir=$(mktemp -d); cd "$dir" || exit 0
  git init -q
  if git fetch -q --depth=1 "$url" ci-status 2>/dev/null; then git checkout -q FETCH_HEAD; else git checkout -q --orphan ci-status; fi
  mkdir -p logs
  { [ -f "$log" ] && tail -c 80000 "$log"; } > "logs/$name.log" || true
  echo "$status ${GITHUB_SHA} $(date -u +%FT%TZ) ${GITHUB_SERVER_URL}/${GITHUB_REPOSITORY}/actions/runs/${GITHUB_RUN_ID}" > "logs/$name.status"
  git add logs
  git -c user.name=rasayel-ci -c user.email=ci@users.noreply.github.com commit -qm "$name: $status" || exit 0
  git push -q "$url" HEAD:refs/heads/ci-status && exit 0
  sleep $((attempt * 3))
done
exit 0
