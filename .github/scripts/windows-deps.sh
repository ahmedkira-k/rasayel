#!/usr/bin/env bash
# Install the Windows app's build/test dependencies from the hash-locked list
# (windows/requirements-lock.txt, made by the "lockfiles" workflow). Run from windows/.
# Every package, direct or not, must match its pinned version and sha256, or pip stops.
set -euo pipefail
python -m pip install -q --require-hashes --no-deps -r requirements-lock.txt
