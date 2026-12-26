#!/usr/bin/env bash
# Opens the debug watch app's demo on a booted Wear OS emulator or watch and fails if any screen
# crashes it: the lyrics, the transport, the settings and the untimed page. Sends no input.
#
#   tools/wear_smoke.sh <adb-serial> <wear-debug.apk> [out-dir]
#
# Leaves a screenshot of each screen in out-dir.
set -euo pipefail

SERIAL="${1:?adb serial}"
APK="${2:?path to wear-debug.apk}"
OUT="${3:-build/wear-smoke}"
PKG="com.tx24.spicyplayer.next.debug"
ACT="$PKG/com.tx24.spicyplayer.wear.WearActivity"
A=(adb -s "$SERIAL")

mkdir -p "$OUT"
"${A[@]}" install -r "$APK" >/dev/null
# Android 13+ asks for it over the first screen.
"${A[@]}" shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS 2>/dev/null || true
"${A[@]}" logcat -b crash -c

# show <name> <action> [extras…]: a fresh start of one screen, which must still be running after.
show() {
  local name="$1" action="$2"; shift 2
  "${A[@]}" shell am force-stop "$PKG"
  "${A[@]}" shell input keyevent KEYCODE_WAKEUP
  "${A[@]}" shell am start -W -a "$action" "$@" -n "$ACT" >/dev/null
  sleep 10
  "${A[@]}" exec-out screencap -p > "$OUT/$name.png"
  # Read whole: a pipe into grep -q can fail under pipefail when it did find the crash.
  local crashes
  crashes="$("${A[@]}" logcat -d -b crash)"
  if [[ $crashes == *"$PKG"* ]] || ! "${A[@]}" shell pidof "$PKG" >/dev/null; then
    echo "$name: the watch app crashed or is gone" >&2
    printf '%s\n' "$crashes" >&2
    exit 1
  fi
  echo "$name: ok"
}

show lyrics com.tx24.spicyplayer.wear.DEMO
show transport com.tx24.spicyplayer.wear.DEMO --es open transport
show settings com.tx24.spicyplayer.wear.DEMO --es open settings
show untimed com.tx24.spicyplayer.wear.DEMO_STATIC
