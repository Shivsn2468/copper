# Masking functions shared by mask.awk (bank SMS) and mask-notifications.awk (payment apps).
# Loaded with @include; the including script sets OUTDIR and KEYFILE (where real -> fake pairs go).

function fake_digits(kind, real, len,    k, n, d) {
  k = kind SUBSEP real
  if (!(k in fake)) {
    n = ++fakes[kind]
    if (kind == "acct" && n <= 9) { d = ""; while (length(d) < len) d = d n }
    else d = sprintf("9%0" (len - 1) "d", n)
    fake[k] = substr(d, 1, len)
    print kind "\t" real "\t" fake[k] > KEYFILE
  }
  return fake[k]
}

# A small counting number for values that keep no shape (UPI IDs, phone numbers).
function fake_num(kind, real,    k) {
  k = kind SUBSEP real
  if (!(k in fake)) {
    fake[k] = ++fakes[kind]
    print kind "\t" real "\t" fake[k] > KEYFILE
  }
  return fake[k]
}

# A fake amount laid out like the real one: same number of rupee digits, commas if it had them,
# the same decimals (".00" stays ".00", other paise become ".50").
function fake_amount(real,    k, whole, dec, len, n, v, out) {
  k = "amount" SUBSEP real
  if (!(k in fake)) {
    whole = real; dec = ""
    if (match(whole, /\.[0-9]+$/)) { dec = substr(whole, RSTART); whole = substr(whole, 1, RSTART - 1) }
    if (dec != "" && dec !~ /^\.0+$/) dec = substr(".50000", 1, length(dec))
    gsub(/,/, "", whole); len = length(whole)
    n = ++fakes["amount"]
    v = 10 ^ (len - 1) + (n * 3709) % (9 * 10 ^ (len - 1))
    out = sprintf("%d", v)
    if (index(real, ",")) out = indian_commas(out)
    fake[k] = out dec
    print "amount\t" real "\t" fake[k] > KEYFILE
  }
  return fake[k]
}

function indian_commas(s,    head, tail) {
  if (length(s) <= 3) return s
  tail = substr(s, length(s) - 2); head = substr(s, 1, length(s) - 3)
  while (length(head) > 2) { tail = substr(head, length(head) - 1) "," tail; head = substr(head, 1, length(head) - 2) }
  return head "," tail
}

# Replaces every match of re in s. f says what to put in its place.
function replace_all(s, re, f,    out, m, start, len, before, after) {
  out = ""
  while (match(s, re)) {
    start = RSTART; len = RLENGTH          # replacement() runs match() too, so keep these
    m = substr(s, start, len)
    before = substr(s, start - 1, 1); after = substr(s, start + len, 1)
    if ((f == "phone" || f == "longnum") && (before ~ /[0-9]/ || after ~ /[0-9]/)) {
      out = out substr(s, 1, start + len - 1)
    } else {
      out = out substr(s, 1, start - 1) replacement(f, m)
    }
    s = substr(s, start + len)
  }
  return out s
}

function person(real,    d) {
  d = fake_num("name", toupper(real))
  return "PERSON " (d <= 26 ? substr("ABCDEFGHIJKLMNOPQRSTUVWXYZ", d, 1) : d)
}

function replacement(f, m,    p, d, h, i, rest) {
  if (f == "upi") {
    h = m; sub(/^[^@]*@/, "", h)
    return "user" fake_num("upi", tolower(m)) "@" h
  }
  if (f == "acct") {                      # XX1234, **1234, ending 1234, a/c 1234 ...
    match(m, /[0-9]+$/); p = substr(m, 1, RSTART - 1); d = substr(m, RSTART)
    return p fake_digits("acct", d, length(d))
  }
  if (f == "phone") {
    d = m; gsub(/[^0-9]/, "", d); d = substr(d, length(d) - 9)
    return sprintf("90000%05d", fake_num("phone", d))
  }
  if (f == "amount") {                    # "Rs.1,789.50" -> "Rs.1,234.50": same digit count, commas and decimals
    match(m, /[0-9][0-9,]*(\.[0-9]+)?$/); p = substr(m, 1, RSTART - 1); h = substr(m, RSTART)
    return p fake_amount(h)
  }
  if (f == "balance") {
    match(m, /[0-9][0-9,]*(\.[0-9]+)?$/)
    return substr(m, 1, RSTART - 1) "12,345.67"
  }
  if (f == "longnum") return m ~ /^90000/ ? m : fake_digits("ref", m, length(m))   # 90000… is already fake
  if (f == "autopay") {                   # "Auto-Pay x1Y2z3 of": the mandate's own code
    match(m, /[^ ]+$/)
    return substr(m, 1, RSTART - 1) "AUTOPAY" sprintf("%03d", fake_num("autopay", substr(m, RSTART)))
  }
  if (f == "link") { sub(/\/[^\/]*$/, "/LINKCODE", m); return m }   # short links can be made for one person
  if (f == "mixed") {                     # reference like ABCDH24123456789: letters become A (they name the bank), digits are faked
    d = m; gsub(/[^0-9]/, "", d); d = fake_digits("ref", d, length(d)); h = ""
    for (p = 1; p <= length(m); p++) {
      if (substr(m, p, 1) ~ /[0-9]/) { h = h substr(d, 1, 1); d = substr(d, 2) } else h = h "A"
    }
    return h
  }
  if (f == "owner") return "OWNER"
  if (f == "name") {                      # "to RAMESH KUMAR": keep the word before, fake the name
    match(m, /^[A-Za-z]+ /); p = substr(m, 1, RLENGTH); h = substr(m, RLENGTH + 1); rest = ""
    if ((i = index(h, ". ")) > 0) { rest = substr(h, i); h = substr(h, 1, i - 1) }   # name ends at ". "
    if (h ~ /^(UPI|VPA|NEFT|IMPS|RTGS|ATM|POS|ECOM|NACH|ACH|NFC|A\/C|AC|INR|RS\.?|ACCOUNT|CARD)( |$)/) return m
    return p person(h) rest
  }
  if (f == "upiname") {                   # "...to Swiggy Ltd." -> "...to PERSON H."
    i = index(m, " to "); h = substr(m, i + 4); sub(/\.$/, "", h)
    if (h ~ /^(VPA |user[0-9]+@|PERSON )/) return m
    return substr(m, 1, i + 3) person(h) "."
  }
  return m
}

function mask(b,    i) {
  b = replace_all(b, "[A-Za-z0-9._-]+@[A-Za-z0-9.-]*[A-Za-z]", "upi")
  b = replace_all(b, "[Xx*]+[0-9]{2,6}", "acct")
  b = replace_all(b, "\\<(ending( with| in)?|a/c( no)?\\.?|ac|acct|account( no)?\\.?|card( no)?\\.?)[ :.-]*[0-9]{3,6}\\>", "acct")
  # Federal Bank's "to block, SMS NO 1234 to ..." holds the real last digits.
  b = replace_all(b, "\\<sms no\\.? [0-9]{3,6}\\>", "acct")
  b = replace_all(b, "(\\+?91[ -]?)?[6-9][0-9]{9}", "phone")
  b = replace_all(b, "\\<(rs|inr)\\.?[ .]*[0-9][0-9,]*(\\.[0-9]+)?|₹ ?[0-9][0-9,]*(\\.[0-9]+)?", "amount")
  b = replace_all(b, "\\<(bal(ance)?|avl\\.? ?bal)\\>[ .:-]*((is|of) )?(rs\\.?|inr|₹)?[ .:-]*[0-9][0-9,]*(\\.[0-9]+)?", "balance")
  b = replace_all(b, "\\<(Auto-Pay|against ID) [A-Za-z0-9]{10}\\>", "autopay")
  b = replace_all(b, "https?://eel\\.nu/[^ ]+", "link")
  # Letter-and-digit references first (UTR ABCDH123...), so their digits are faked only once.
  b = replace_all(b, "[A-Za-z]+[0-9][A-Za-z0-9]*[0-9]{5,}[A-Za-z0-9]*|[0-9]{5,}[A-Za-z]+[A-Za-z0-9]*", "mixed")
  b = replace_all(b, "[0-9]{9,}", "longnum")
  for (i in OWNER_NAMES) b = replace_all(b, OWNER_NAMES[i], "owner")
  # Banks write UPI and NEFT names in capitals after "to", "from", "by" or "beneficiary".
  # Mixed-case merchants ("to Spotify") and card merchants ("at SPOTIFY") are kept.
  IGNORECASE = 0
  b = replace_all(b, "\\<([Tt]o|[Ff]rom|[Bb]y|[Bb]eneficiary) [A-Z][A-Z0-9.&/'-]*( [A-Z0-9.&/'-]+)*[A-Z.]", "name")
  IGNORECASE = 1
  # Federal Bank writes UPI payees in any case: "via UPI to Ramesh K. Ref". Every one is faked.
  b = replace_all(b, "\\<UPI on [^ ]+ ([0-9:]+ )?(at [0-9:]+ )?to [^.]+\\.|\\<UPI to [^.]+\\.", "upiname")
  return b
}

