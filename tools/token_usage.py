"""Measure the tokens one Claude Code session and its subagents used, for a /fix-review report.

usage: python -I tools/token_usage.py SESSION [--since ISO-TIME] [--projects DIR]

SESSION is a session id, the path of its transcript (`<id>.jsonl`), or `current`: the most recently
written transcript of a session started in this working folder. A transcript is looked up under DIR
(default `~/.claude/projects`), whose folder names are the session's starting folder with every
character other than a letter or digit replaced by `-`. Subagent transcripts are the `subagents/*.jsonl` files in the folder
named for the session, each with a `.meta.json` giving its description; a resumed agent keeps one
transcript, so its row covers every resumption. With --since, only entries at or after that time
count, so one phase of a long session can be measured; it is an ISO 8601 time, with `T` or a space
before the time, and a time without an offset is local time.

Effective tokens weight cache reads at 0.1, cache writes at 2 and output at 5 times a plain input
token, which is roughly how they are priced. Prints one Markdown table: one row per subagent in
start order, the lead session, and the total, after a first line naming the transcript and its
session id. Reads transcripts only.
"""
from __future__ import annotations

import argparse
from datetime import datetime, timezone
import json
import re
from pathlib import Path

WEIGHTS = {'input_tokens': 1.0, 'cache_creation_input_tokens': 2.0, 'cache_read_input_tokens': 0.1, 'output_tokens': 5.0}


def parse_time(text: str) -> datetime:
    """Reads an ISO 8601 time, `Z` included; a time without an offset is local time."""
    text = text.strip().replace(' ', 'T', 1).replace('Z', '+00:00')
    # Python 3.10 reads only 3 or 6 fraction digits; PowerShell's `-Format o` writes 7.
    text = re.sub(r'\.(\d+)', lambda m: '.' + (m.group(1) + '000000')[:6], text, count=1)
    moment = datetime.fromisoformat(text)
    return moment.astimezone(timezone.utc)


def measure(path: Path, since: datetime | None) -> dict:
    """Totals one transcript: raw and effective tokens, model calls, tool calls, first timestamp."""
    calls: dict[str, dict] = {}
    total = {'raw': 0, 'effective': 0.0, 'calls': 0, 'tools': 0, 'first': None}
    for line in path.read_text(encoding='utf-8', errors='replace').splitlines():
        try:
            entry = json.loads(line)
        except ValueError:
            continue
        stamp = entry.get('timestamp') or ''
        if since is not None:
            try:
                if parse_time(stamp) < since:
                    continue
            except ValueError:
                continue
        message = entry.get('message') if isinstance(entry.get('message'), dict) else {}
        usage = message.get('usage')
        if entry.get('type') != 'assistant' or not isinstance(usage, dict):
            continue
        # One model call may be written as several entries, one per content block, each carrying
        # the call's usage, an early one possibly a partial count: keep each field's largest value
        # per message id, and count tool uses in every entry.
        content = message.get('content')
        if isinstance(content, list):
            total['tools'] += sum(1 for c in content if isinstance(c, dict) and c.get('type') == 'tool_use')
        call = calls.setdefault(message.get('id') or f'{path.name}:{len(calls)}', dict.fromkeys(WEIGHTS, 0))
        for k in WEIGHTS:
            call[k] = max(call[k], int(usage.get(k) or 0))
        if total['first'] is None and stamp:
            total['first'] = stamp
    for call in calls.values():
        total['raw'] += sum(call.values())
        total['effective'] += sum(w * call[k] for k, w in WEIGHTS.items())
    total['calls'] = len(calls)
    return total


def find_transcript(session: str, projects: Path, cwd: Path | None = None) -> Path:
    if session == 'current':
        name = re.sub(r'[^A-Za-z0-9]', '-', str((cwd or Path.cwd()).resolve())).lower()
        folders = [f for f in projects.iterdir() if f.is_dir() and f.name.lower() == name] if projects.is_dir() else []
        newest = max((p for f in folders for p in f.glob('*.jsonl')), key=lambda p: p.stat().st_mtime, default=None)
        if newest is None:
            raise SystemExit(f'no transcript for {cwd or Path.cwd()} under {projects}')
        return newest
    path = Path(session)
    if path.suffix == '.jsonl' and path.is_file():
        return path
    matches = sorted(projects.glob(f'*/{session}.jsonl'))
    if not matches:
        raise SystemExit(f'no transcript {session}.jsonl under {projects}')
    return matches[0]


def report(lead: Path, since: datetime | None) -> str:
    rows = []
    for sub in sorted((lead.parent/lead.stem/'subagents').glob('*.jsonl')):
        meta = sub.with_suffix('.meta.json')
        description = sub.stem
        if meta.is_file():
            try:
                description = json.loads(meta.read_text(encoding='utf-8')).get('description') or description
            except ValueError:
                pass
        totals = measure(sub, since)
        if totals['calls']:
            rows.append((totals['first'] or '', description, totals))
    rows.sort(key=lambda r: r[0])
    lines = [f'Transcript: {lead} (session {lead.stem})', '', '| Agent | Started | Raw tokens | Effective | Model calls | Tool calls |', '| --- | --- | --- | --- | --- | --- |']

    def row(name, start, t, bold=False):
        cells = [name, start[:16].replace('T', ' '), f"{t['raw']/1e6:.2f}M", f"{t['effective']/1e6:.2f}M", str(t['calls']), str(t['tools'])]
        if bold:
            cells = [f'**{c}**' if c else c for c in cells]
        lines.append('| ' + ' | '.join(cells) + ' |')

    subtotal = {'raw': 0, 'effective': 0.0, 'calls': 0, 'tools': 0}
    for start, name, t in rows:
        row(name.replace('|', '/'), start, t)
        for k in subtotal:
            subtotal[k] += t[k]
    row(f'Subagents ({len(rows)})', '', subtotal, bold=True)
    main = measure(lead, since)
    row('Lead session', main['first'] or '', main)
    row('Total', '', {k: subtotal[k] + main[k] for k in subtotal}, bold=True)
    return '\n'.join(lines) + '\n'


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('session')
    parser.add_argument('--since')
    parser.add_argument('--projects', default=str(Path.home()/'.claude'/'projects'))
    args = parser.parse_args(argv)
    since = parse_time(args.since) if args.since else None
    print(report(find_transcript(args.session, Path(args.projects)), since), end='')
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
