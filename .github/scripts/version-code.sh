#!/usr/bin/env bash
# Prints the Android versionCode for a CI build: minutes since 2025-01-01 (UTC).
# It only goes up, whichever workflow builds (merge to main or a v* tag), so each
# new release-signed APK installs over the last one. Room left: thousands of years
# (Android allows up to 2100000000).
echo $(( ($(date -u +%s) - $(date -u -d 2025-01-01 +%s)) / 60 ))
