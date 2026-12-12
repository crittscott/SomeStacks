"""Record the owner's "not a problem" flags from periodic-review files in dev/mod/mod-review-decisions.md.

The owner rejects a finding by adding one line to it in its reviews/<Topic>.md file:

    - **Not a problem:** <short reason>

Subcommands (run from the checkout; --root names another checkout):

  list
      Print every flagged finding in reviews/ not yet recorded. Exits 0.

  record
      Add one entry per flagged finding to dev/mod/mod-review-decisions.md, under
      "## Findings the owner judged not a problem", and change each flag line to
      "- **Not a problem (recorded):** <reason>" so it is never recorded twice.
      Writes nothing and exits 1 when a flag has no reason or sits outside a finding.

An entry names the finding's title, its review topic, and the files from its Where line
without line numbers, so it stays true when the code moves; the reason is the owner's text.
"""
from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

DECISIONS = 'dev/mod/mod-review-decisions.md'
SECTION = '## Findings the owner judged not a problem'
FLAG = re.compile(r'^(\s*-\s*)\*\*Not a problem:\*\*(.*)$', re.IGNORECASE)
RECORDED = '**Not a problem (recorded):**'
WHERE = re.compile(r'^\s*-\s*\*\*Where:\*\*(.*)$', re.IGNORECASE)
FILE = re.compile(r'(?:[\w.\-]*[/\\])*([\w.\-]+\.(?:java|json|json5|gradle|kts|properties|toml|md|mcmeta|png|nbt|py|ps1|txt|xml|yml|yaml|cfg|jinja))\b')
FINDING = re.compile(r'^###\s+(?:\d+\.\s*)?(.+?)\s*$')


def newline_of(text: str) -> str:
    return '\r\n' if '\r\n' in text else '\n'


def topic_of(path: Path, lines: list[str]) -> str:
    for line in lines:
        if line.startswith('# Review:'):
            return line[len('# Review:'):].strip()
    return path.stem


def files_in(where: str) -> list[str]:
    seen: list[str] = []
    for match in FILE.finditer(where.replace('`', ' ')):
        name = match.group(1)
        if name not in seen:
            seen.append(name)
    return seen


def scan(root: Path) -> tuple[list[dict], list[str]]:
    """Return the unrecorded flags in root's review files and any flag errors."""
    flags, errors = [], []
    for path in sorted((root/'reviews').glob('*.md')):
        text = path.read_bytes().decode('utf-8')
        lines = text.splitlines()
        topic = topic_of(path, lines)
        title, where = None, ''
        for index, line in enumerate(lines):
            heading = FINDING.match(line)
            if heading:
                title, where = heading.group(1), ''
                continue
            if line.startswith('## ') or line.startswith('# '):
                title, where = None, ''
                continue
            if title is not None and (w := WHERE.match(line)):
                where = w.group(1)
                continue
            flag = FLAG.match(line)
            if not flag:
                continue
            reason = flag.group(2).strip()
            if title is None:
                errors.append(f'{path.name}:{index + 1}: flag outside a finding')
            elif not reason:
                errors.append(f'{path.name}:{index + 1}: flag without a reason')
            else:
                flags.append({'file': path, 'line': index, 'topic': topic, 'title': title, 'where': where, 'reason': reason})
    return flags, errors


def entry(flag: dict) -> str:
    files = files_in(flag['where'])
    place = f"{flag['topic']} review" + (f"; {', '.join(files)}" if files else '')
    reason = flag['reason'].rstrip()
    if reason[-1] not in '.!?':
        reason += '.'
    return f"- {flag['title']} ({place}): not a problem. {reason}"


def add_entries(text: str, entries: list[str]) -> str:
    nl = newline_of(text)
    lines = text.splitlines()
    existing = set(lines)
    entries = [e for e in entries if e not in existing]
    if not entries:
        return text
    if SECTION not in lines:
        while lines and not lines[-1].strip():
            lines.pop()
        lines += ['', SECTION, '']
    start = lines.index(SECTION) + 1
    end = next((i for i in range(start, len(lines)) if lines[i].startswith('## ')), len(lines))
    body = [l for l in lines[start:end] if l.strip() and l.strip() != 'None yet.']
    section = [''] + body + entries + ([''] if end < len(lines) else [])
    return nl.join(lines[:start] + section + lines[end:]) + nl


def mark_recorded(path: Path, indices: set[int]) -> None:
    text = path.read_bytes().decode('utf-8')
    nl = newline_of(text)
    lines = text.splitlines()
    for i in indices:
        flag = FLAG.match(lines[i])
        lines[i] = f'{flag.group(1)}{RECORDED}{flag.group(2)}'
    path.write_bytes((nl.join(lines) + (nl if text.endswith(('\n', '\r')) else '')).encode('utf-8'))


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument('command', choices=('list', 'record'))
    parser.add_argument('--root', type=Path, default=Path('.'))
    args = parser.parse_args(argv)
    flags, errors = scan(args.root)
    for error in errors:
        print(f'ERROR {error}')
    if args.command == 'list':
        for flag in flags:
            print(f"{flag['file'].name}: {flag['title']} -- {flag['reason']}")
        print(f'{len(flags)} unrecorded flag(s)')
        return 0
    if errors:
        print('Nothing recorded: fix the flags above first.')
        return 1
    if not flags:
        print('No unrecorded flags.')
        return 0
    decisions = args.root/DECISIONS
    if not decisions.is_file():
        print(f'ERROR {DECISIONS} not found in {args.root}')
        return 1
    text = decisions.read_bytes().decode('utf-8')
    decisions.write_bytes(add_entries(text, [entry(f) for f in flags]).encode('utf-8'))
    by_file: dict[Path, set[int]] = {}
    for flag in flags:
        by_file.setdefault(flag['file'], set()).add(flag['line'])
    for path, indices in by_file.items():
        mark_recorded(path, indices)
    for flag in flags:
        print(f"recorded {flag['file'].name}: {flag['title']}")
    print(f'{len(flags)} flag(s) recorded in {DECISIONS}')
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
