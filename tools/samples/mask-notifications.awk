# Picks sample notifications from samples/raw/notifications.txt (made by pull-notifications.sh) and masks
# them. Writes samples/notifications.txt and the real-to-fake key samples/raw/notification-mask-key.txt.
#
# Run from the repo root in Git Bash:
#   gawk -f tools/samples/mask-notifications.awk samples/raw/notifications.txt
#
# Same masking as the bank SMS (mask-lib.awk): UPI IDs, account digits, phone numbers, amounts, balances,
# reference numbers and the owner's name. Payment apps write names in ordinary case ("Paid to Ramesh
# Kumar"), so on top of that every run of capitalised words is replaced by PERSON A, B, ... unless all
# its words are on the ALLOWED list of ordinary words below. Shop names are faked too; the parsers
# don't need the real ones. Dates are kept: run fake_dates.py next.

@include "tools/samples/mask-lib.awk"

BEGIN {
  RS = "-----\n"
  IGNORECASE = 1
  PER_TYPE = 3          # newest notifications of each type, per app
  MAX_SHAPES = 8        # up to this many differently worded notifications of one type
  OUTDIR = "samples"
  KEYFILE = OUTDIR "/raw/notification-mask-key.txt"
  printf "" > KEYFILE
  "git config user.name" | getline OWNER          # the owner's name, not written here
  split(tolower(OWNER), OWNER_NAMES, " ")

  APP["com.phonepe.app"] = "phonepe"
  APP["com.google.android.apps.nbu.paisa.user"] = "gpay"
  APP["net.one97.paytm"] = "paytm"
  APP["in.amazon.mShop.android.shopping"] = "amazon"
  APP["in.org.npci.upiapp"] = "bhim"
  APP["com.mobikwik_new"] = "mobikwik"
  APP["money.jupiter"] = "jupiter"

  split("a about account accounts added add alert amazon amount an and app at auto autopay balance bank " \
        "been bhim bill by card cash cashback check collect completed credited debited delivered details " \
        "done due failed for from get google gpay has have here hi id in inr is it jupiter kotak lite " \
        "mandate mobikwik money my new no now of offer on or order owner paid pay payment payments paytm " \
        "pending person phonepe received receive recharge ref refund refunded reminder request requested " \
        "rewards reward rs scan scratch self sent send successful successfully success tap the this to today " \
        "transaction transactions transfer transferred txn upi via view wallet was we with won you you've your " \
        "a b c d e f g h i j k l m n o p q r s t u v w x y z", w, " ")
  for (i in w) ALLOWED[w[i]] = 1
}

{
  n = index($0, "\n"); if (n == 0) next
  split(substr($0, 1, n - 1), head, "\t")
  pkg = head[1]; when = head[2]
  app = (pkg in APP) ? APP[pkg] : ""; if (app == "") next
  delete f
  split(substr($0, n + 1), lines, "\n")
  for (i in lines) if ((j = index(lines[i], "\t")) > 0) f[substr(lines[i], 1, j - 1)] = substr(lines[i], j + 1)
  all = f["title"] " " f["text"] " " f["big"] " " f["sub"]
  type = type_of_notification(all)
  key = app SUBSEP type
  shape = shape_of(f["title"] " | " f["text"])
  if (!((key SUBSEP shape) in seen_shape) && shapes[key] < MAX_SHAPES) {
    seen_shape[key SUBSEP shape] = 1; shapes[key]++
    pick(app, type, when)
  } else if (taken[key] < PER_TYPE) {
    pick(app, type, when)
  }
}

function type_of_notification(b,    t) {
  t = tolower(b)
  if (t ~ /fail|declin|unsuccess|could not|not processed|rejected/) return "failed"
  if (t ~ /refund|revers/) return "refund"
  if (t ~ /cashback|reward|scratch/) return "cashback"
  if (t ~ /request|collect/) return "request"
  if (t ~ /\<lite\>/) return "lite"
  if (t ~ /wallet|balance/ && t ~ /added|top.?up|load/) return "wallet-topup"
  if (t ~ /received|credited|paid you|sent you/) return "credit"
  if (t ~ /paid|sent|debited|payment (was )?successful|transferred/) return "debit"
  return "other"
}

function shape_of(b,    t, w, i, s) {
  t = tolower(b); gsub(/[0-9]+/, "#", t)
  split(t, w, /[^a-z#|]+/)
  s = ""; for (i = 1; i <= 4; i++) s = s " " w[i]
  return s
}

function pick(app, type, when,    s) {
  taken[app SUBSEP type]++
  count[app]++
  s = sprintf("=== %s-%02d | %s | %s\n", app, count[app], type, when ~ /^[0-9]{13}$/ ? strftime("%Y-%m-%d", int(when / 1000)) : "date unknown")
  s = s "title: " mask_all(f["title"]) "\n"
  s = s "text: " mask_all(f["text"]) "\n"
  if (f["big"] != "" && f["big"] != f["text"]) s = s "big: " mask_all(f["big"]) "\n"
  if (f["sub"] != "") s = s "sub: " mask_all(f["sub"]) "\n"
  out[++picked] = s
}

# The SMS masks, then every capitalised name that isn't made only of ordinary words.
function mask_all(s,    out, m, start, len, words, i, plain) {
  if (s == "") return ""
  s = mask(s)
  out = ""
  IGNORECASE = 0
  while (match(s, /[A-Z][A-Za-z.'&-]*( [A-Z][A-Za-z.'&-]*)*/)) {
    start = RSTART; len = RLENGTH
    m = substr(s, start, len)
    split(m, words, " "); plain = 1
    # XX before already-faked account digits ("XX1111") is kept too.
    for (i in words) { w1 = tolower(words[i]); gsub(/[.'&-]+$/, "", w1); if (!(w1 in ALLOWED) && w1 !~ /^x+$/) plain = 0 }
    out = out substr(s, 1, start - 1) (plain ? m : person(m))
    s = substr(s, start + len)
  }
  IGNORECASE = 1
  return out s
}

END {
  file = OUTDIR "/notifications.txt"
  printf "# App notifications: real, masked. UPI IDs, account digits, phone numbers, reference\n" > file
  printf "# numbers, amounts, balances and every name (people and shops) are fake. Dates are real.\n" > file
  printf "# Each block: === id | type guess | date posted, then the notification's title, text,\n" > file
  printf "# expanded text (big, if different) and sub-text (sub, if any).\n\n" > file
  for (i = 1; i <= picked; i++) print out[i] > file
  close(file)
  for (a in count) print a ": " count[a] " notifications"
  print picked " notifications -> " file
}
