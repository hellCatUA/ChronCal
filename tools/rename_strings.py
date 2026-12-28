#!/usr/bin/env python3
"""Puts ChronCal's name back into the translations while merging a KashCal release.

A release that rewrites a line with KashCal's name, or a line next to one, conflicts in all 68
translations at once. Take KashCal's version of them and run this from the repository's root:

    git checkout --theirs -- 'app/src/main/res/values-*/strings.xml'
    python3 tools/rename_strings.py

It renames the app everywhere except in the strings that mean KashCal itself, drops the strings of
the icons ChronCal removed, and restores the lines ChronCal words its own way, as HEAD has them.
Settle the English values/strings.xml by hand, then run BrandNameTest.
"""
import re
import subprocess
import sys
from pathlib import Path

RES = Path("app/src/main/res")

# KashCal's name as its Chinese translations write it.
CHINESE_NAMES = ("开序历", "開序曆")

# Strings about KashCal itself. The same list as BrandNameTest.ABOUT_KASHCAL.
ABOUT_KASHCAL = {
    "about_based_on", "about_help_detail", "about_support_title", "booking_card_body", "recap_support_detail",
}

# Strings of the icons with KashCal's logo and mascot.
REMOVED = ("app_icon_kash", "app_icon_supporter", "app_icon_supporter_calendar", "app_icon_support_cta")

# Lines that differ from KashCal's in more than the name.
OWN = {
    "values-uk": (
        "about_based_on", "about_help_detail", "drawer_account_offline", "restore_confirm_from",
        "restore_error_version_too_new",
    ),
    "values-en-rGB": ("about_help_detail", "restore_confirm_from", "restore_error_version_too_new"),
    "values-zh-rCN": ("about_support_title",),
    "values-zh-rTW": ("about_support_title",),
}

HAN = r"[\u3400-\u9fff]"


def line_of(name: str) -> re.Pattern:
    return re.compile(rf'^[ \t]*<string name="{name}"[^>]*>.*?</string>\n', re.M | re.S)


def rename(text: str) -> str:
    for name in CHINESE_NAMES:
        # The Latin name is set off from Chinese characters by spaces.
        text = re.sub(rf"(?<={HAN}){name}", f" {name}", text)
        text = re.sub(rf"{name}(?={HAN})", f"{name} ", text).replace(name, "ChronCal")
    return text.replace("KashCal", "ChronCal")


def convert(theirs: str, ours: str, own: tuple) -> str:
    for name in REMOVED:
        theirs = line_of(name).sub("", theirs)
    kept = re.compile("|".join(line_of(n).pattern for n in sorted(ABOUT_KASHCAL)), re.M | re.S)
    out, end = [], 0
    for match in kept.finditer(theirs):
        out += [rename(theirs[end:match.start()]), match.group(0)]
        end = match.end()
    text = "".join(out) + rename(theirs[end:])
    for name in own:
        line = line_of(name).search(ours)
        if not line:
            continue
        if line_of(name).search(text):
            text = line_of(name).sub(lambda _: line.group(0), text, count=1)
        else:  # ChronCal's own string: back after the line it follows in HEAD
            before = ours[:line.start()].splitlines(keepends=True)[-1]
            text = text.replace(before, before + line.group(0), 1)
    return text


def main() -> int:
    files = sorted(RES.glob("values-*/strings.xml"))
    if not files:
        print("Run this from the repository's root.", file=sys.stderr)
        return 1
    differ = []
    for file in files:
        shown = subprocess.run(["git", "show", f"HEAD:{file}"], capture_output=True)
        ours = shown.stdout.decode("utf-8") if shown.returncode == 0 else ""
        text = convert(file.read_text(encoding="utf-8"), ours, OWN.get(file.parent.name, ()))
        if "<<<<<<<" in text:
            print(f"{file} still has conflict marks: take KashCal's version first.", file=sys.stderr)
            return 1
        file.write_text(text, encoding="utf-8")
        if text != ours:
            differ.append(file.parent.name)
    print(f"{len(files)} files. Different from HEAD: {', '.join(differ) or 'none'}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
