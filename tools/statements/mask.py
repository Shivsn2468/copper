"""Makes samples/kotak-statement.csv: a small, made-up statement laid out like the real one in samples/raw.

  python -I -X utf8 tools/statements/mask.py

Every name, number, amount, balance, date and time is made up; one or two rows are kept for each kind of row.
It also checks the real file and prints only counts and yes/no answers, never what is in it.
"""
import csv
import datetime
import io
import pathlib
import random
import re
from collections import Counter

RAW = pathlib.Path("samples/raw/kotak-statement.csv")
OUT = pathlib.Path("samples/kotak-statement.csv")
# Words a bank prints. Anything else might be personal, so it is replaced.
KNOWN = set("""
account statement date transaction transactions value description no number period from to currency inr branch nominee name ifsc micr
sl chq ref amount dr cr balance closing opening on for the of and is with upi neft imps rtgs pcd charge charges int pd sent paid via money
""".split())
secret = random.SystemRandom()
people = {}


def word(match):
    real = match[0]
    if real.lower() in KNOWN:
        return real
    fake = people.setdefault(real.lower(), "WORD" + "ABCDEFGHIJKLMNOPQRSTUVWXYZ"[len(people) // 26 % 26] + "ABCDEFGHIJKLMNOPQRSTUVWXYZ"[len(people) % 26])
    return fake if real.isupper() else fake.lower() if real.islower() else fake.title()


def digits(text):
    return re.sub(r"\d", lambda m: str(secret.randint(1, 9)), text)


def masked(text):
    return digits(re.sub(r"[^\W\d_]+", word, text))


def rupees(paise):
    whole, rest = divmod(paise, 100)
    head, tail = str(whole)[:-3], str(whole)[-3:]
    groups = []
    while head:
        groups.insert(0, head[-2:])
        head = head[:-2]
    return ",".join(groups + [tail]) + f".{rest:02d}"


def paise(text):
    return int(text.replace(",", "").replace(".", ""))


def signed(amount, side):
    return paise(amount) * (1 if side == "CR" else -1)


raw = RAW.read_bytes().decode("utf-8-sig")
rows = list(csv.reader(io.StringIO(raw)))
top = next(i for i, r in enumerate(rows) if r and r[0] == "Sl. No.")
body = [r for r in rows[top + 1:] if len(r) == 9]
times = [datetime.datetime.strptime(r[1], "%d-%m-%Y %H:%M:%S") for r in body]
upi = [r for r in body if r[3].startswith("UPI/")]
parts = [re.fullmatch(r"UPI/(.*)/([^/]*)/(\d{12})/(.*)", r[3]) for r in upi]
real_balance = [signed(r[7], r[8]) for r in body]
print("rows", len(body), "| numbered in order", [int(r[0]) for r in body] == list(range(1, len(body) + 1)),
      "| oldest first", times == sorted(times), "| steps back in time", sum(a > b for a, b in zip(times, times[1:])))
print("each balance follows from the one before:",
      sum(b == a + signed(r[5], r[6]) for a, b, r in zip(real_balance, real_balance[1:], body[1:])), "of", len(body) - 1)
print("UPI rows", len(upi), "| name/bank/number/note", sum(p is not None for p in parts),
      "| number same in both columns", sum(p is not None and r[4] == "UPI-" + p[3] for p, r in zip(parts, upi)),
      "| repeated in the description", len(upi) - len({p[3] for p in parts if p}), "| in the last column", len(upi) - len({r[4] for r in upi}))
sms = RAW.with_name("all.txt")
if sms.exists():
    known = set(re.findall(r"(?<!\d)\d{12}(?!\d)", sms.read_text(encoding="utf-8", errors="replace")))
    print("in the bank SMS: number from the description", sum(p is not None and p[3] in known for p in parts),
          "| from the last column", sum(r[4][4:] in known for r in upi))
print("name lengths", sorted(Counter(len(p[1]) for p in parts if p).items()))
print("lengths of the bank part", sorted(Counter(len(p[2]) for p in parts if p).items()))
print("amounts all like 1,234.56:", all(re.fullmatch(r"(\d{1,2},)*\d{1,3}\.\d\d", r[i]) for r in body for i in (5, 7)),
      "| value date differs from the day paid", sum(r[1][:10] != r[2] for r in body),
      "| at exactly midnight", sum(t.time() == datetime.time() for t in times))
print("line after the rows says the last balance:", any(len(r) == 1 and "Closing Balance" in r[0] and paise(r[0].split("INR ")[1]) == abs(real_balance[-1]) for r in rows[top:] if r and "INR " in r[0]))

kinds, kept = Counter(), []
for r in body:
    shape = re.sub(r"\d+", "9", re.sub(r"[^\W\d_]+", lambda m: m[0] if m[0].lower() in KNOWN else "x", r[3])) + r[6]
    kinds[shape] += 1
    if kinds[shape] <= (1 if len(kinds) > 12 else 2):
        kept.append(r)

when = datetime.datetime(2026, secret.randint(5, 8), secret.randint(1, 28), 21, 0)
balance, made = 2_500_000, []
for r in kept:
    when += datetime.timedelta(hours=secret.randint(5, 40), minutes=secret.randint(0, 59), seconds=secret.randint(0, 59))
    size = len(r[5].split(".")[0].replace(",", ""))
    amount = secret.randint(10 ** min(size - 1, 3), 10 ** min(size, 4) - 1) * 100 + secret.choice((0, 0, 0, 50, 75))
    if r[6] == "DR" and amount >= balance:
        amount = 100 * secret.randint(10, 99)
    balance += amount if r[6] == "CR" else -amount
    number, other = digits("9" * 12), digits("9" * 12)
    day = when.strftime("%d-%m-%Y")
    text = re.sub(r"\d{2}-\d{2}-\d{4}", "\0", r[3])
    p = re.fullmatch(r"UPI/(.*)/([^/]*)/(\d{12})/(.*)", text)
    if p:
        text, ref = f"UPI/{masked(p[1])}/{masked(p[2])}/{number}/{masked(p[4])}", "UPI-" + other
    else:
        text, ref = masked(text), masked(r[4])
    value = when.strftime("%d-%m-%Y") if r[1][:10] == r[2] else (when - datetime.timedelta(1)).strftime("%d-%m-%Y")
    text = text.replace("\0", day)
    made.append([when.strftime("%d-%m-%Y %H:%M:%S"), value, text, ref, rupees(amount), r[6], rupees(balance), "CR"])

out = io.StringIO()
writer = csv.writer(out, quoting=csv.QUOTE_ALL, lineterminator="\n")
first, last = made[0][0][:10].replace("-", "/"), made[-1][0][:10].replace("-", "/")
for r in rows[:top]:
    if not r:
        out.write("\n")
        continue
    writer.writerow([f"From {first} To {last}" if c.startswith("From ") else masked(c) for c in r])
writer.writerow(rows[top])
for i, r in enumerate(made, 1):
    writer.writerow([str(i), *r])
for r in rows[top + 1 + len(body):]:
    if not r:
        out.write("\n")
    elif "Closing Balance" in r[0]:
        writer.writerow([f"Closing Balance as on {last} INR {made[-1][6]}"])
    else:
        writer.writerow([masked(c) for c in r])
result = out.getvalue()

# Nothing from the real file may be left, apart from the words a bank prints.
left = {w for w in re.findall(r"[^\W_]{3,}", raw) if w.lower() not in KNOWN and not re.fullmatch(r"\d{3,4}", w)} & set(re.findall(r"[^\W_]{3,}", result))
if left:
    raise SystemExit(f"Not written: {len(left)} real words or numbers would be left")
OUT.write_text(result, encoding="utf-8", newline="\n")
print("wrote", OUT, "with", len(made), "of", len(body), "rows; kinds of row:", len(kinds))
