#!/usr/bin/env bash
# Copies the payment apps' notifications that are in the phone's notification shade right now (over USB,
# with adb) into samples/raw/notifications.txt. Run it again after more payments: new ones are added,
# ones already copied are skipped. samples/raw/ is git-ignored: real notifications never get committed.
#
# Only the six payment apps (PhonePe, Google Pay, Paytm, Amazon, BHIM, MobiKwik) are kept. Notifications
# Android marks as sensitive (OTPs) and anything that looks like an OTP are left out.
# Prints counts only, never notification text.
#
# Run from the repo root in Git Bash:  bash tools/samples/pull-notifications.sh
set -euo pipefail
export MSYS_NO_PATHCONV=1

ADB="${ADB:-/c/Android/Sdk/platform-tools/adb.exe}"
OUT="samples/raw/notifications.txt"
mkdir -p samples/raw
touch "$OUT"

"$ADB" shell dumpsys notification --noredact \
  | tr -d '\r' \
  | gawk -v out="$OUT" '
      BEGIN {
        split("com.phonepe.app com.google.android.apps.nbu.paisa.user net.one97.paytm " \
              "in.amazon.mShop.android.shopping in.org.npci.upiapp com.mobikwik_new", p, " ")
        for (i in p) apps[p[i]] = 1
        OTP = "\\<otp\\>|one[ -]?time pass|verification code|do not share|don.?t share"
        # Records already saved, so a second run adds only new ones.
        RS = "-----\n"
        while ((getline rec < out) > 0) saved[rec] = 1
        close(out); RS = "\n"
      }
      function finish_field() {
        if (field == "") return
        v = value
        sub(/^[A-Za-z]+ \(/, "", v); sub(/\)$/, "", v)
        if (v == "null") v = ""
        gsub(/[\t\n]+/, " ", v)
        f[field] = v
        field = ""
      }
      function flush(   rec) {
        finish_field()
        if (pkg in apps && !sensitive && (f["title"] f["text"] f["big"]) != "") {
          if (tolower(f["title"] " " f["text"] " " f["big"] " " f["sub"]) ~ OTP) { otp++ }
          else {
            rec = pkg "\t" when "\ntitle\t" f["title"] "\ntext\t" f["text"] "\nbig\t" f["big"] "\nsub\t" f["sub"] "\n"
            if (rec in saved) old++
            else { saved[rec] = 1; printf "%s-----\n", rec >> out; added[pkg]++; new++ }
          }
        }
        pkg = ""; when = ""; sensitive = 0; delete f
      }
      match($0, /NotificationRecord\([^ ]+ pkg=([^ ]+)/, m) { flush(); pkg = m[1]; next }
      pkg == "" { next }
      # Any "name=value" line ends the field being read (values can run over several lines).
      match($0, /^ +([A-Za-z][A-Za-z0-9_.]*)=/, k) {
        finish_field()
        rest = substr($0, RLENGTH + 1)
        if (k[1] == "android.title") { field = "title"; value = rest }
        else if (k[1] == "android.text") { field = "text"; value = rest }
        else if (k[1] == "android.bigText") { field = "big"; value = rest }
        else if (k[1] == "android.subText") { field = "sub"; value = rest }
        else if (k[1] == "when" && when == "") { when = rest; sub(/\/.*/, "", when) }   # "when/created", in ms
        else if (k[1] == "mSensitiveContent" && rest == "true") sensitive = 1
        next
      }
      field != "" { value = value "\n" $0 }
      END {
        flush()
        for (a in added) print "  " added[a] " new from " a
        printf "Added %d new, %d already saved, %d left out as OTP (text not shown).\n", new, old, otp
      }
    '

echo "$OUT now holds $(grep -c '^-----$' "$OUT") notifications."
