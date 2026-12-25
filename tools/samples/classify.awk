# Sorts the messages in samples/raw/all.txt into rough types by keywords.
# Used by the sample tools; the real parser comes later and does not use this.
# A record is: "sender<TAB>date" line, body lines, then a "-----" line.

function bank_of(sender) {
  if (sender ~ /-KOTAKB/) return "kotak"
  if (sender ~ /-FEDBNK/) return "jupiter"
  return "other"
}

function type_of(b,    t) {
  t = tolower(b)
  if (t ~ /fail|declin|unsuccess|could not be|not processed|rejected/) return "failed"
  if (t ~ /revers/) return "reversal"
  if (t ~ /refund/) return "refund"
  if (t ~ /salary|\<sal\>/) return "salary"
  if (t ~ /interest/ && t ~ /credited/) return "interest"
  if (t ~ /withdrawn ?@/ || (t ~ /\<atm\>|cash withdraw/ && t ~ /withdraw|debited/)) return "atm"
  if (t ~ /\<neft\>/) return "neft"
  if (t ~ /\<imps\>/) return "imps"
  if (t ~ /\<rtgs\>/) return "rtgs"
  if (t ~ /\<card\>/ && t ~ /spent|used|debited|transaction of|txn of|purchase/) return "card"
  if (t ~ /\<spent\>/) return "card"
  if (t ~ /\<upi\>|vpa|@/ && t ~ /credited|received/) return "upi-credit"
  if (t ~ /\<upi\>|vpa|@/ && t ~ /debited|sent|paid/) return "upi-debit"
  if (t ~ /credited/) return "other-credit"
  if (t ~ /debited/) return "other-debit"
  return "not-a-payment"
}
