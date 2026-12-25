"""Shows only the layout of a statement: digits become 9, and words outside a fixed list of banking terms become x.
Usage: python -I -X utf8 tools/statements/shape.py samples/raw/<file>"""
import re
import sys
from collections import Counter

KNOWN = set("""
account statement date transaction transactions value description narration particulars details chq cheque ref reference no number
debit credit withdrawal deposit amount balance opening closing dr cr currency inr sr sl branch name address period from to for the
of and type nominee customer id crn ifsc micr code status active savings current total summary count time mode end generated
upi imps neft rtgs atm atw pos pcd ecom mb ib nach ach ecs emi int interest pd paid sent received recd recvd rev reversal refund chrg charge charges
gst sgst cgst tax sms fee cash wdl dep deposit card visa rupay lite add money mandate autopay bill salary transfer trf txn os via with is on by
kotak mahindra bank jan feb mar apr may jun jul aug sep oct nov dec am pm
""".split())


def shape(text):
    text = re.sub(r"[^\W\d_]+", lambda m: m[0] if m[0].lower() in KNOWN else "x", text)
    return re.sub(r"\d", "9", text)


raw = open(sys.argv[1], "rb").read()
encoding = "utf-16" if raw[:2] in (b"\xff\xfe", b"\xfe\xff") else "utf-8-sig"
text = raw.decode(encoding, "replace")
print("encoding", encoding, "| CRLF", "\r\n" in text, "| tabs", "\t" in text, "| lines", text.count("\n"), "| undecodable", text.count("\ufffd"))
lines = text.splitlines()
for line in lines[:28]:
    print("|", shape(line))
print("... kinds of line after that:")
for line, times in Counter(re.sub(r"9+", "9", shape(l)) for l in lines[28:]).most_common(45):
    print(times, "|", line)
print("... the end:")
for line in lines[-12:]:
    print("|", shape(line))
