#!/bin/sh
set -eu

root=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd -P)
pid_file="$root/build/compose-hot-reload/session.pid"
export KOTLIN_CLI_NO_WELCOME_BANNER=1
exec "$root/kotlin" --log-level=off run --project-dir="$root/scripts/compose-hot-reload/mcp" -- "$pid_file"
