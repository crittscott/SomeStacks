"""Read-only build-contract checks and workspace blocker reports; runs no Gradle or Git."""
import argparse
import hashlib
import json
from pathlib import Path
import re


def properties(path):
    if not path.is_file():
        return {}
    return dict(re.findall(r'^\s*([\w.]+)\s*=\s*(.*?)\s*$', path.read_text(encoding='utf-8-sig'), re.M))


def tokens(text):
    # Only recognize the managed conversion forms below. Other Groovy is unknown,
    # never proof that an arbitrary mod-owned build is compatible.
    pattern = r"'(?:\\.|[^'\\])*'|\"(?:\\.|[^\"\\])*\"|//[^\n]*|/\*[\s\S]*?\*/|[\w$]+|[^\s]"
    return [m.group() for m in re.finditer(pattern, text)
            if not m.group().startswith(('//', '/*'))]


def binding(root, path):
    return dict(path=path.relative_to(root).as_posix(),
                hash=hashlib.sha256(path.read_bytes()).hexdigest())


def top_level_statement(text, start):
    depth = 0
    for token in text[:start]:
        if token == '{':
            depth += 1
        elif token == '}':
            depth -= 1
    return depth == 0 and (start == 0 or text[start - 1] in ('}', ';'))


def inspect(root):
    root = root.resolve()
    platform = root / 'gradle/platform.properties'
    if not platform.is_file():
        raise ValueError('Missing gradle/platform.properties: ' + str(root))
    props = properties(platform)
    enabled = props.get('enabled_platforms', '').split(',')
    if not all(re.fullmatch(r'[a-z][a-z0-9_-]*', name) for name in enabled):
        raise ValueError('Missing or invalid enabled_platforms: ' + str(root))
    result = dict(schema=1, root=str(root), checks=[], blockers=[], evidence=[binding(root, platform)])
    if 'forge' not in enabled:
        result['checks'].append(dict(check='forge-access-conversion', status='not-applicable'))
        return result
    script = root / 'forge/build.gradle'
    if not script.is_file():
        raise ValueError('Enabled Forge module has no build.gradle: ' + str(root))
    result['evidence'].append(binding(root, script))
    text = tokens(script.read_text(encoding='utf-8-sig'))
    # The diagnosed collision is Loom no-remap's task-based conversion. Remapping
    # Loom has a different contract; do not extrapolate this check to its boolean option.
    marker = tokens("loom.getForge().convertAccessWideners(tasks.named('shadowJar'),")
    matches = []
    for i in range(len(text) - len(marker)):
        if text[i:i + len(marker)] != marker:
            continue
        tail = text[i + len(marker):]
        if len(tail) < 3 or not re.fullmatch(r"'[^'\\/]+\.accesswidener'", tail[0]):
            matches.append(('unknown', None))
            continue
        prefix = tokens('if (loom.accessWidenerPath.isPresent()) {')
        guarded = tokens("if (loom.accessWidenerPath.isPresent() && !file('src/main/resources/META-INF/accesstransformer.cfg').exists()) {")
        suffix = tail[1:]
        exact_end = suffix[:2] == [')', '}'] or suffix[:3] == [')', ';', '}']
        guarded_start, plain_start = i - len(guarded), i - len(prefix)
        status = ('supplied-transformer-preserved' if exact_end and guarded_start >= 0
                  and text[guarded_start:i] == guarded and top_level_statement(text, guarded_start)
                  else 'unconditional-conversion' if exact_end and plain_start >= 0
                  and text[plain_start:i] == prefix and top_level_statement(text, plain_start) else 'unknown')
        matches.append((status, tail[0][1:-1]))
    if not matches:
        result['checks'].append(dict(check='forge-access-conversion', status='unknown',
                                     reason='No recognized task-based managed conversion rule; no compatibility claim.'))
        return result
    for status, name in matches:
        check = dict(check='forge-access-conversion', status=status)
        if name:
            widener = root / 'common/src/main/resources' / name
            supplied = root / 'forge/src/main/resources/META-INF/accesstransformer.cfg'
            for path in (widener, supplied):
                if path.is_file():
                    result['evidence'].append(binding(root, path))
            if status == 'supplied-transformer-preserved' and not supplied.is_file():
                # The guard only matters once a mod supplies its own transformer; without one
                # the common widener is converted as before, so say that instead.
                check['status'] = status = 'widener-converted'
            if status == 'unconditional-conversion' and widener.is_file() and supplied.is_file():
                blocker = dict(code='forge-access-transformer-collision', stage='package',
                               message='A supplied Forge access transformer collides with unconditional common-widener conversion on shadowJar.',
                               action='Adopt the managed supplied-transformer guard; preserve all mod-owned access rules.',
                               evidence=list(result['evidence']))
                result['blockers'].append(blocker)
                check['status'] = 'blocked'
        result['checks'].append(check)
    return result


def workspace(root, releases):
    root = root.resolve()
    if not releases:
        answers = root / '.copier-answers.yml'
        value = re.search(r'^release_versions:\s*[\'\"]?([\d.,]+)[\'\"]?\s*$',
                          answers.read_text(encoding='utf-8-sig'), re.M)
        if not value:
            raise ValueError('Supply --release for each checkout, or a scalar release_versions Copier answer')
        releases = value[1].split(',')
    rows, groups = [], {}
    for release in releases:
        if not re.fullmatch(r'\d+(?:\.\d+)+', release):
            raise ValueError('Invalid release directory: ' + release)
        try:
            check = inspect(root / release)
            row = dict(release=release, verification='pending', preflight=check)
            for blocker in check['blockers']:
                groups.setdefault(blocker['code'], dict(code=blocker['code'], stage=blocker['stage'],
                                                       message=blocker['message'], releases=[]))['releases'].append(release)
        except (ValueError, OSError) as error:
            row = dict(release=release, verification='pending', error=str(error))
        rows.append(row)
    return dict(schema=1, root=str(root), releases=rows, sharedBlockers=list(groups.values()),
                note='Read-only configuration evidence. No builds ran; every release still requires its own validation.')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--root', type=Path, default=Path.cwd())
    parser.add_argument('--workspace', action='store_true')
    parser.add_argument('--release', action='append')
    parser.add_argument('--output', type=Path, required=True)
    args = parser.parse_args()
    data = workspace(args.root, args.release) if args.workspace else inspect(args.root)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(data, indent=2) + '\n', encoding='utf-8')
    blockers = data.get('blockers', data.get('sharedBlockers', []))
    print(f'Preflight: {len(blockers)} known packaging blocker(s); evidence: {args.output}')
    for blocker in blockers:
        print(blocker['code'] + ': ' + blocker['message'])


if __name__ == '__main__':
    main()
