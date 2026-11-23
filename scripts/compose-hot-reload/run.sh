#!/bin/sh
set -eu

root=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd -P)
case "${1:-preview}" in
    preview) module=composer-preview ;;
    app) module=jvm-app ;;
    *) printf 'Usage: sh scripts/compose-hot-reload/run.sh [preview|app] [app arguments...]\n' >&2; exit 2 ;;
esac
if [ "$#" -gt 0 ]; then shift; fi

session_dir="$root/build/compose-hot-reload"
platform=$(uname -s)
build_root=${HARNESS_HOT_RELOAD_BUILD_ROOT:-}
if [ -z "$build_root" ]; then
    if [ "$platform" = Darwin ]; then
        # Keep the hot build's class snapshots off the checkout volume on macOS.
        project_key=$(printf '%s' "$root" | shasum -a 256)
        build_root="$HOME/Library/Caches/kmp-harness/compose-hot-reload/${project_key%% *}"
    else
        build_root="$session_dir/toolchain"
    fi
fi
case "$build_root" in
    /*) ;;
    *) printf 'HARNESS_HOT_RELOAD_BUILD_ROOT must be an absolute path\n' >&2; exit 2 ;;
esac
mkdir -p "$session_dir"
lock="$session_dir/launch.lock"
if ! mkdir "$lock" 2>/dev/null; then
    printf 'A hot reload launch already owns %s\n' "$lock" >&2
    exit 1
fi
overlay=
trap '[ -z "$overlay" ] || rm -rf -- "$overlay"; rmdir "$lock"' EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
cd "$root"

# Kotlin Toolchain 0.14.1 always watches sources in hot reload mode. Keep its CLI
# distribution intact and shadow only the watcher in this launcher process.
version=$(sed -n 's/^kotlin_cli_version=//p' "$root/kotlin")
if [ "$version" != 0.14.1 ]; then
    printf 'The manual Compose Hot Reload launcher needs to be verified with Kotlin Toolchain %s\n' "$version" >&2
    exit 1
fi
case "$platform" in
    Darwin) default_cli_cache="$HOME/Library/Caches/JetBrains/Kotlin/cli" ;;
    Linux) default_cli_cache="$HOME/.cache/JetBrains/Kotlin/cli" ;;
    *) printf 'The manual Compose Hot Reload launcher supports macOS and Linux.\n' >&2; exit 1 ;;
esac
cli_cache=${KOTLIN_CLI_BOOTSTRAP_CACHE_DIR:-$default_cli_cache}
"$root/kotlin" --version >&2
cli_cache=$(cd -- "$cli_cache" && pwd -P)
distribution="$cli_cache/kotlin-cli-$version"
javac=javac
if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/javac" ]; then javac="$JAVA_HOME/bin/javac"; fi
if ! command -v "$javac" >/dev/null 2>&1; then
    printf 'The manual Compose Hot Reload launcher needs a JDK with javac on PATH or in JAVA_HOME.\n' >&2
    exit 1
fi
mkdir -p "$build_root"
overlay=$(mktemp -d "$build_root/manual-cli.XXXXXX")
mkdir "$overlay/bin" "$overlay/classes"
for entry in lib extra kotlin-cli.args; do ln -s "$distribution/$entry" "$overlay/$entry"; done
"$javac" --release 17 -cp "$overlay/lib/*" -d "$overlay/classes" \
    "$root/scripts/compose-hot-reload/WatchPathsKt.java"
awk '
    $0 == "set -- -cp \"$classpath\" org.jetbrains.amper.cli.MainKt \"$@\"" {
        sub(/\$classpath/, "$kotlin_cli_dist_dir/classes:$classpath"); matched++
    }
    { print }
    END { if (matched != 1) exit 1 }
' "$distribution/bin/launcher.sh" > "$overlay/bin/launcher.sh" || {
    printf 'Could not prepare the manual Kotlin Toolchain launcher.\n' >&2
    exit 1
}

export KOTLIN_TOOLCHAIN_BUILD_DIR="$build_root/$module"
printf 'Compose Hot Reload build directory: %s\n' "$KOTLIN_TOOLCHAIN_BUILD_DIR" >&2
KOTLIN_CLI_WRAPPER_PATH="$root/kotlin" KOTLIN_CLI_BOOTSTRAP_CACHE_DIR="$cli_cache" \
    sh "$overlay/bin/launcher.sh" run --project-dir="$root" -m "$module" --compose-hot-reload \
    --jvm-args="-Dcompose.reload.pidFile=$session_dir/session.pid" -- "$@"
