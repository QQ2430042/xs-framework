#!/usr/bin/env bash
# Build boot jars for one or all deployment assemblies.
# Usage: build.sh [<mode>|all]   (default: all)
# Modes are the single list ALL_MODES in common.sh; artifact is xs-app-<mode>.
set -euo pipefail
source "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/common.sh"

TARGET="${1:-all}"
cd "$ROOT"

JAVA_BIN="$(resolve_java)"
export JAVA_HOME="$(dirname "$(dirname "$JAVA_BIN")")"
export PATH="$JAVA_HOME/bin:$PATH"
info "using $(dirname "$JAVA_BIN")"

if [ "$TARGET" = "all" ]; then
  MODULES="$(for m in $ALL_MODES; do printf 'xs-app-%s,' "$m"; done)"
  MODULES="${MODULES%,}"
  info "building all boot jars: $MODULES"
  mvn -B -ntp -pl "$MODULES" -am clean package
else
  case " $ALL_MODES " in
    *" $TARGET "*)
      info "building $TARGET boot jar"
      mvn -B -ntp -pl "xs-app-$TARGET" -am clean package
      ;;
    *) fail "target must be one of: $ALL_MODES, all" ;;
  esac
fi

for mode in $ALL_MODES; do
  if [ "$TARGET" = "all" ] || [ "$TARGET" = "$mode" ]; then
    mode_config "$mode" || true
    info "artifact: $JAR"
  fi
done
