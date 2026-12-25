"""Looks for personal details in what git would publish, before it is pushed. The repository is PUBLIC.

Compares the text of commits with the real messages and statements in samples/raw (which stay on this laptop),
and never prints a real value: only what kind it is and where it was found.

  python tools/privacy/check.py public/main..<commit>  what a push to the public repository would add
  python tools/privacy/check.py --all-public          everything already on GitHub
Exit code: 0 clean, 1 something found, 2 couldn't check.
"""
import csv
import pathlib
import re
import subprocess
import sys

RAW = pathlib.Path("samples/raw")
FORBIDDEN = re.compile(r"^samples/raw/|\.xlsx?$|expense tracker app plan|\.(jks|keystore|p12|copperbackup|db)$|^local\.properties$", re.I)
# Company names that say nothing about the owner by themselves. Add a name only if it is a well-known business.
PUBLIC_NAMES = {
    "google", "google play", "google pay", "spotify", "spotify si", "swiggy", "swiggy ltd", "zomato", "zepto", "amazon",
    "amazon pay", "amazonin", "flipkart", "paytm", "phonepe", "mobikwik", "bhim", "uber", "ola", "rapido", "irctc",
    "blinkit", "bigbasket", "bookmyshow", "decathlon", "instamart", "myntra", "jio", "airtel", "netflix", "kotak bank", "federal bank", "jupiter", "hdfc bank", "icici bank",
    # As banks shorten them in SMS.
    "zepto mark", "flipkart paymen", "icici ba", "hdfc bank l", "bharat con", "irctc cf", "reliance jio",
}


def git(*args):
    done = subprocess.run(["git", *args], capture_output=True, text=True, encoding="utf-8", errors="replace")
    if done.returncode:
        fail(f"git {args[0]} failed")
    return done.stdout


def fail(message):
    print("Couldn't check:", message)
    sys.exit(2)


def private_values():
    """kind -> real values, lower case, from the raw messages and this laptop."""
    files = [f for f in RAW.glob("*.txt")] if RAW.is_dir() else []
    if not files:
        fail("samples/raw has no messages to compare with")
    text = "\n".join(f.read_text(encoding="utf-8", errors="replace") for f in files if "key" not in f.name)
    values = {
        "long number": set(re.findall(r"(?<!\d)\d{8,}(?!\d)", text)),
        "account or card ending": set(re.findall(r"(?:[Xx*]{1,}|\bA/?[Cc] |\bno\.? {1,2}|ending (?:with |in )?)(\d{3,4})(?!\d)", text)),
        "UPI ID": set(re.findall(r"[\w.\-]{3,}@[a-z]{2,}", text)),
        "reference code": {
            code for code in re.findall(r"(?<![\w/])[A-Za-z0-9]{9,}(?![\w])", text)
            if re.search(r"\d", code) and re.search(r"[A-Za-z]", code) and not re.fullmatch(r"\d{1,2}[A-Za-z]{3}\d{2,4}|[Xx]+\d+", code)
        },
        "link code": set(re.findall(r"https?://\S+/(?=[\w-]*[\d_])([\w-]{6,})", text)),
        "name": {
            name.strip(" .") for name in re.findall(
                r"(?:\bto|\bfrom|beneficiary|\bby|towards|spent@|withdrawn@) ([A-Z][A-Za-z0-9 .&'-]{3,40}?)(?= on |\. ?Ref|\.UPI|\.Ref|\. UPI|\. UTR| for | is | till |,|-Federal)", text)
        },
    }
    # Bank statements: names between slashes, and the name, address and numbers above the payments.
    for statement in RAW.glob("*.csv"):
        rows = list(csv.reader(statement.read_text(encoding="utf-8-sig", errors="replace").splitlines()))
        top = next((i for i, r in enumerate(rows) if r and r[0] == "Sl. No."), 0)
        words = set("account statement currency inr branch nominee name ifsc micr period no no. from to savings india bank kotak mahindra phase".split())
        header = " ".join(cell for r in rows[:top] for cell in r)
        values["name on the statement"] = values.get("name on the statement", set()) | {
            w for w in re.findall(r"[^\W\d_]{5,}", header) if w.lower() not in words
        }
        values["long number"] |= set(re.findall(r"(?<!\d)\d{8,}(?!\d)", header))
        for r in rows[top + 1:]:
            if len(r) == 9:
                values["long number"] |= set(re.findall(r"(?<!\d)\d{8,}(?!\d)", r[3] + " " + r[4]))
                payee = re.match(r"(?:UPI|PCD/\d+)/([^/]+)/|NEFT \S+ (.+)", r[3])
                if payee:
                    values["name"].add((payee[1] or payee[2]).strip())
    email = git("config", "user.email").strip()
    values["your email"] = {email} if email else set()
    values["your own name"] = set(git("config", "user.name").split()) | {pathlib.Path.home().name}
    values["your Windows folder"] = {str(pathlib.Path.home()), pathlib.Path.home().as_posix()}
    return {kind: {v.lower() for v in found if len(v) > 2} for kind, found in values.items()}


def matcher(kind, found):
    if kind == "name":
        found = {v for v in found if v not in PUBLIC_NAMES and len(v) > 4}
    if not found:
        return None
    words = "|".join(re.escape(v) for v in sorted(found, key=len, reverse=True))
    before = r"(?:[x*]{1,}|\ba/?c (?:no\. )?|ending (?:with |in )?)" if kind == "account or card ending" else r"(?<![\w])"
    return re.compile(before + "(" + words + r")(?![\w])", re.I)


def main():
    if len(sys.argv) != 2:
        print(__doc__)
        sys.exit(2)
    revs = ["--remotes=public"] if sys.argv[1] == "--all-public" else [sys.argv[1]]
    matchers = {k: m for k, v in private_values().items() if (m := matcher(k, v))}
    hits, commit, path = {}, "", ""
    for line in git("log", "-p", "--no-color", "--format=commit %h%n+%B%n+%an %ae %cn %ce", *revs).splitlines():
        if line.startswith("commit "):
            commit, path = line[7:], "(commit message or author)"
        elif line.startswith("+++ "):
            path = line[6:]
            if FORBIDDEN.search(path):
                hits.setdefault(("file that must stay on the laptop", path), {})[""] = commit
        elif line.startswith("+"):
            if path.startswith("samples/") and "Dates are real" in line:
                hits.setdefault(("real dates (run tools/samples/fake_dates.py)", path), {})[""] = commit
            for kind, pattern in matchers.items():
                for m in pattern.finditer(line):
                    hits.setdefault((kind, path), {})[m.group(1).lower()] = commit
    if not hits:
        print("Clean: no personal details found.")
        return
    for (kind, path), values in sorted(hits.items()):
        print(f"FOUND {kind}: {len(values)} in {path} (e.g. commit {next(iter(values.values()))})")
    sys.exit(1)


main()
