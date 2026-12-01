#!/usr/bin/env bash
# Stop one or all deployment assemblies.
# Usage: stop.sh [<mode>|all]   (modes: $ALL_MODES in common.sh)
set -euo pipefail
source "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/common.sh"

TARGET="${1:-all}"

stop_one() {
  local mode="$1"
  mode_config "$mode" 2>/dev/null || { info "$mode: no boot jar, skipping"; return 0; }
  if ! is_running "$PID_FILE"; then
    info "$mode is not running"
    return 0
  fi
  local pid
  pid="$(cat "$PID_FILE")"
  info "stopping $mode (pid $pid)"
  kill "$pid" 2>/dev/null || true
  local i
  for i in $(seq 1 30); do
    kill -0 "$pid" 2>/dev/null || break
    sleep 1
  done
  if kill -0 "$pid" 2>/dev/null; then
    kill -9 "$pid" 2>/dev/null || true
  fi
  rm -f "$PID_FILE"
  info "$mode stopped"
}

case "$TARGET" in
  all) for m in $ALL_MODES; do stop_one "$m"; done ;;
  *)
    case " $ALL_MODES " in
      *" $TARGET "*) stop_one "$TARGET" ;;
      *) fail "target must be one of: $ALL_MODES, all" ;;
    esac
    ;;
esac
