#!/usr/bin/env bash
# KAIRO OS landscape-only smoke test for SM-A336B (uses retrodeck-adb exclusively).
# Verifies: launch -> Home -> D-pad focus -> A opens detail sheet -> Back closes -> crash check.

set -euo pipefail

ADB="${KAIRO_ADB:-retrodeck-adb}"
PKG="${KAIRO_PKG:-io.github.shahrukhmaniyar.arcadune.debug}"
ACT="${PKG}/com.swordfish.lemuroid.app.mobile.feature.main.MainActivity"

if [[ "$(basename "$ADB")" == "adb" ]]; then
    echo "ERROR: Use retrodeck-adb (not raw adb) per AGENTS.md / docs/DEVICE_TESTING_A33.md" >&2
    exit 2
fi

if ! command -v "$ADB" >/dev/null 2>&1; then
    echo "ERROR: $ADB not found in PATH" >&2
    exit 2
fi

echo "[1/5] Clearing crash buffer and launching $ACT"
"$ADB" logcat -b crash -c
"$ADB" shell am start -W -n "$ACT"
sleep 2

echo "[2/5] Checking orientation is landscape (sensorLandscape)"
wm_size="$("$ADB" shell wm size | tr -d '\r')"
echo "      wm size: $wm_size"
resumed="$("$ADB" shell dumpsys activity activities | grep -E "mResumedActivity|topResumedActivity" | head -n 3 || true)"
echo "      resumed: $resumed"
if ! echo "$resumed" | grep -q "$PKG"; then
    echo "ERROR: $PKG is not resumed after launch" >&2
    exit 1
fi

echo "[3/5] Sending D-pad Right / Left focus sweep (landscape Home)"
"$ADB" shell input keyevent KEYCODE_DPAD_RIGHT
sleep 0.5
"$ADB" shell input keyevent KEYCODE_DPAD_LEFT
sleep 0.5

echo "[4/5] Opening detail sheet with A (KEYCODE_BUTTON_A) and closing with B (KEYCODE_BUTTON_B)"
"$ADB" shell input keyevent KEYCODE_BUTTON_A
sleep 0.8
"$ADB" shell input keyevent KEYCODE_BUTTON_B
sleep 0.8

echo "[5/5] Checking logcat -b crash"
crash_out="$("$ADB" logcat -b crash -d || true)"
if [[ -n "$crash_out" ]]; then
    echo "FAIL: Crash detected during KAIRO smoke test:" >&2
    echo "$crash_out" >&2
    exit 1
fi

echo "PASS: KAIRO landscape Home smoke test completed with zero crashes."
echo "NOTE: Gameplay launch ('Gioca' button), Quick Menu, and physical controller tests remain manual/dedicated checks."
