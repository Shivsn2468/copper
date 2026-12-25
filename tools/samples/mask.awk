# Picks sample messages from samples/raw/all.txt and masks them.
# Writes samples/kotak.txt, samples/jupiter.txt and the real-to-fake key samples/raw/mask-key.txt.
#
# Run from the repo root in Git Bash:
#   gawk -f tools/samples/classify.awk -f tools/samples/mask.awk samples/raw/all.txt
#
# Every real value always gets the same fake value, so the parser can still tell accounts apart.
# Dates are kept (run tools/samples/fake_dates.py next to replace them). Amounts get a fake of the same size and layout (the same real amount always gets the
# same fake, so linked messages still match). Balances all read 12,345.67.

BEGIN {
  RS = "-----\n"
  IGNORECASE = 1
  PER_TYPE = 3          # newest messages of each type, per bank
  MAX_SHAPES = 6        # up to this many differently worded messages of one type
  OUTDIR = "samples"
  KEYFILE = OUTDIR "/raw/mask-key.txt"
  # The owner's own name comes from git's settings, so it isn't written here.
  "git config user.name" | getline OWNER
  split(tolower(OWNER), OWNER_NAMES, " ")
}

{
  n = index($0, "\n"); if (n == 0) next
  split(substr($0, 1, n - 1), head, "\t")
  sender = head[1]; date = head[2]; body = substr($0, n + 1)
  sub(/\n+$/, "", body)
  bank = bank_of(sender); if (bank == "other") next
  type = type_of(body)
  key = bank SUBSEP type
  shape = shape_of(body)
  if (!((key SUBSEP shape) in seen_shape) && shapes[key] < MAX_SHAPES) {
    seen_shape[key SUBSEP shape] = 1; shapes[key]++
    pick(bank, type, sender, date, body)
  } else if (taken[key] < PER_TYPE) {
    pick(bank, type, sender, date, body)
  }
}

function shape_of(b,    t, w, i, s) {
  t = tolower(b); gsub(/[0-9]+/, "#", t)
  split(t, w, /[^a-z#]+/)
  s = ""; for (i = 1; i <= 3; i++) s = s " " w[i]
  return s
}

function pick(bank, type, sender, date, body) {
  taken[bank SUBSEP type]++
  count[bank]++
  out[bank, count[bank]] = sprintf("=== %s-%02d | %s | %s | %s\n%s\n", bank, count[bank], type, sender,
    strftime("%Y-%m-%d", int(date / 1000)), mask(body))
}

@include "tools/samples/mask-lib.awk"

END {
  title["kotak"] = "Kotak Mahindra Bank (senders ...-KOTAKB)"
  title["jupiter"] = "Jupiter, sent by Federal Bank (senders ...-FEDBNK)"
  for (bk in count) {
    file = OUTDIR "/" bk ".txt"
    printf "# %s: real SMS, masked. Account and card numbers, UPI IDs, phone numbers,\n", title[bk] > file
    printf "# reference numbers, amounts, balances and names are fake. Dates are real.\n" > file
    printf "# Each block: === id | type guess | sender | date received\n\n" > file
    for (i = 1; i <= count[bk]; i++) print out[bk, i] > file
    close(file)
    print bk ": " count[bk] " messages -> " file
  }
}
