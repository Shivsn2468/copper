"""Replaces the real dates and times in the masked samples with made-up ones. Run it after the maskers:

  python tools/samples/fake_dates.py

Each message is moved by its own random number of days, kept nowhere, so the real dates can't be worked
out. Layouts stay the same ("21Dec26" stays that shape), because the readers depend on them.
"""
import datetime
import pathlib
import random
import re

REAL = "Dates are real."
FAKE = "Dates and times are made up."
MONTHS = "Jan Feb Mar Apr May Jun Jul Aug Sep Oct Nov Dec".split()
DATE = re.compile(
    r"(?<!\d)(?:(?P<iso>\d{4}-\d{2}-\d{2})"
    r"|(?P<d>\d{1,2})(?P<s1>[-/ ]?)(?P<m>\d{2}|(?i:" + "|".join(MONTHS) + r"))(?P<s2>[-/' ]?)(?P<y>\d{4}|\d{2}))(?!\d)")
TIME = re.compile(r"(?<!\d)([01]\d|2[0-3])([:.])([0-5]\d)(?=:[0-5]\d|[AP]M| |\.|$|\b)(:[0-5]\d)?")
secret = random.SystemRandom()


def moved(match, days):
    if match["iso"]:
        return (datetime.date.fromisoformat(match["iso"]) + datetime.timedelta(days)).isoformat()
    month = match["m"]
    named = not month.isdigit()
    if not named and (not match["s1"] or match["s1"] != match["s2"]):
        return match[0]                       # just digits next to each other, not a date
    number = MONTHS.index(month.title()) + 1 if named else int(month)
    year = int(match["y"]) + (2000 if len(match["y"]) == 2 else 0)
    try:
        new = datetime.date(year, number, int(match["d"])) + datetime.timedelta(days)
    except ValueError:
        return match[0]
    name = MONTHS[new.month - 1]
    name = name.upper() if month.isupper() else name
    day = str(new.day) if len(match["d"]) == 1 else f"{new.day:02d}"
    return day + match["s1"] + (name if named else f"{new.month:02d}") + match["s2"] + str(new.year)[-len(match["y"]):]


def fake_time(match):
    hour = secret.randint(1, 11) if match[2] == "." else secret.randint(8, 21)
    seconds = f":{secret.randint(0, 59):02d}" if match[4] else ""
    return f"{hour:02d}{match[2]}{secret.randint(0, 59):02d}{seconds}"


def fake(text):
    days = -secret.randint(20, 330)
    text = DATE.sub(lambda m: moved(m, days), text)
    return TIME.sub(lambda m: fake_time(m) if m[2] == ":" or text[m.end():m.end() + 2] in ("AM", "PM") else m[0], text)


def main():
    for path in sorted(pathlib.Path("samples").glob("*.txt")):
        text = path.read_text(encoding="utf-8")
        if REAL not in text:
            print(f"{path}: already done")
            continue
        head, *blocks = re.split(r"(?m)^(?==== )", text)
        path.write_text(head.replace(REAL, FAKE) + "".join(fake(b) for b in blocks), encoding="utf-8", newline="\n")
        print(f"{path}: {len(blocks)} messages")


if __name__ == "__main__":
    main()
