#!/usr/bin/env bash
# Copies bank SMS from the phone (over USB, with adb) into samples/raw/all.txt.
# samples/raw/ is git-ignored: the real messages never get committed or uploaded.
# OTP messages are left out by the phone's own query, so they never reach the laptop.
# Prints counts only, never message text.
#
# Run from the repo root in Git Bash:  bash tools/samples/pull-sms.sh
set -euo pipefail
export MSYS_NO_PATHCONV=1

ADB="${ADB:-/c/Android/Sdk/platform-tools/adb.exe}"
OUT="samples/raw/all.txt"
mkdir -p samples/raw

# Senders: Kotak (…-KOTAKB) and Federal Bank (…-FEDBNK, which sends Jupiter's messages).
SENDERS="(address LIKE '%-KOTAKB%' OR address LIKE '%-FEDBNK%')"
# Anything that looks like an OTP or a secret code is skipped on the phone.
NO_OTP="body NOT LIKE '%OTP%' AND body NOT LIKE '%one time%' AND body NOT LIKE '%one-time%'"
NO_OTP="$NO_OTP AND body NOT LIKE '%verification code%' AND body NOT LIKE '%passcode%'"
NO_OTP="$NO_OTP AND body NOT LIKE '%do not share%' AND body NOT LIKE '%don''t share%'"

"$ADB" shell "content query --uri content://sms/inbox --projection address:date:body \
  --where \"$SENDERS AND $NO_OTP\" --sort \"date DESC\"" \
  | tr -d '\r' \
  | gawk '
      function flush() { if (have) { print sender "\t" date; print body; print "-----" } }
      /^Row: [0-9]+ address=/ {
        flush(); have = 1
        line = $0
        sub(/^Row: [0-9]+ address=/, "", line)
        i = index(line, ", date="); sender = substr(line, 1, i - 1); line = substr(line, i + 7)
        i = index(line, ", body="); date = substr(line, 1, i - 1); body = substr(line, i + 7)
        next
      }
      have { body = body "\n" $0 }
      END { flush() }
    ' > "$OUT"

echo "Saved $(grep -c '^-----$' "$OUT") messages to $OUT (text not shown)."
