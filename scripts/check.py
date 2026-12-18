"""The mechanical checks of the source tree (process.md §3).

    python scripts/check.py                    run every check
    python scripts/check.py deps static        run the named checks
    python scripts/check.py --review           also list notes: call sites for review, line counts
    python scripts/check.py --tables           print what was read from the documents' tables
    python scripts/check.py --update-protocol  record the protocol fingerprint (ADR-5 §7)
    python scripts/check.py --self-test        run the scripts' own tests on throwaway trees
    --root DIR, --docs DIR                     check another tree, or read other documents

Exit code 0 when every check passes, 1 when any fails (2 for a usage or document error).
Output: one line per failure, "file:line: rule: message", then one summary line per check.
"""
import argparse
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))

from checklib import checks  # noqa: E402
from checklib.docs import Arch, DocError  # noqa: E402
from checklib.tree import Tree  # noqa: E402


def main(argv=None):
    if hasattr(sys.stdout, 'reconfigure'):
        sys.stdout.reconfigure(encoding='utf-8', errors='replace')
    ap = argparse.ArgumentParser(description='Mechanical checks of the source tree (process.md §3).')
    ap.add_argument('checks', nargs='*', help='checks to run: ' + ', '.join(checks.CHECKS))
    ap.add_argument('--root', default=str(HERE.parent), help='the source tree (default: universal/)')
    ap.add_argument('--docs', default=None, help='the documents (default: <root>/docs, else universal/docs)')
    ap.add_argument('--protocol', default=str(HERE / 'protocol.txt'), help='the protocol file of ADR-5 §7')
    ap.add_argument('--review', action='store_true', help='also print notes and reports')
    ap.add_argument('--tables', action='store_true', help='print what was read from the documents')
    ap.add_argument('--update-protocol', action='store_true', help='record the protocol fingerprint')
    ap.add_argument('--self-test', action='store_true', help='run the self-test')
    args = ap.parse_args(argv)

    if args.self_test:
        from checklib import selftest
        return selftest.run(HERE / 'check.py')

    root = Path(args.root).resolve()
    docs = Path(args.docs) if args.docs else (root / 'docs' if (root / 'docs').is_dir() else HERE.parent / 'docs')
    if args.update_protocol:
        ok, msg = checks.update_protocol(root, args.protocol)
        print(('updated: ' if ok else 'refused: ') + msg)
        return 0 if ok else 1

    unknown = [c for c in args.checks if c not in checks.CHECKS]
    if unknown:
        print(f'unknown check: {", ".join(unknown)}; the checks are {", ".join(checks.CHECKS)}')
        return 2
    try:
        arch = Arch(docs)
    except DocError as e:
        print(f'document error: {e}')
        return 2

    if args.tables:
        for src, text in arch.notes:
            print(f'{src}: {text}')
        print()

    tree = Tree(root, arch)
    names = args.checks or list(checks.CHECKS)
    results = []
    for name in names:
        r = checks.Result(name)
        fn = checks.CHECKS[name][0]
        if name == 'protocol':
            checks.check_protocol(tree, arch, r, args.protocol)
        else:
            fn(tree, arch, r)
        results.append(r)

    failed = 0
    for r in results:
        for where, line, rule, msg in r.failures:
            print(f'{where}:{line}: {rule}: {msg}')
        failed += len(r.failures)
    for r in results:
        reports = [n for n in r.notes if 'report' in n[2]]
        shown = r.notes if args.review else reports
        for where, line, rule, msg in shown:
            print(f'  note {where}:{line}: {rule}: {msg}')
    print()
    for r in results:
        state = 'FAIL' if r.failures else 'ok  '
        extra = f'{len(r.failures)} failures; ' if r.failures else ''
        notes = len([n for n in r.notes if 'report' not in n[2]])
        more = f'; {notes} notes (--review)' if notes and not args.review else ''
        print(f'{state} {r.name:9} {extra}{r.summary}{more}')
    if arch.unread and not args.tables:
        print(f'     {len(arch.unread)} table cells were read only in part; --tables prints them')
    return 1 if failed else 0


if __name__ == '__main__':
    sys.exit(main())
