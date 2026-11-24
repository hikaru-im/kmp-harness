#!/bin/sh
set -eu

# Create a disposable, synthetic-only Git repository. This does not register it
# with the desktop app or create a project/thread.
if [ "$#" -gt 1 ]; then
  printf 'Usage: %s [new-directory]\n' "$0" >&2
  exit 2
fi
if [ "$#" -eq 1 ]; then
  fixture=$1
  if [ -e "$fixture" ]; then
    printf 'Refusing to overwrite existing path: %s\n' "$fixture" >&2
    exit 1
  fi
  mkdir -p "$(dirname "$fixture")"
  mkdir "$fixture"
else
  fixture=$(mktemp -d "${TMPDIR:-/tmp}/harness-96-changes.XXXXXX")
fi

cd "$fixture"
git init -q
git config user.name 'Replica Fixture'
git config user.email 'replica-fixture@invalid.example'
printf 'Synthetic baseline\n' > README.txt
git add README.txt
git -c user.name='Replica Fixture' -c user.email='replica-fixture@invalid.example' commit -qm 'fixture baseline'
printf 'Synthetic changed line\n' >> README.txt
printf 'Synthetic untracked fixture file\n' > untracked.txt
printf '%s\n' "$fixture"
