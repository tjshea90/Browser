#!/usr/bin/env python3
"""ATV2g: check an Auto-tune v2 report pair (the .json and its .md AI brief) and print what an agent should read first.

  python3 -B -I tools/autotune_brief.py RUN.json [RUN.md]     a file pair (the .md defaults to the same name)
  python3 -B -I tools/autotune_brief.py                       the newest pair under optimizer/v2/ on main of the private clone

It never trusts the brief: every decision of the JSON must appear in the brief with the same verdict and gain, the brief must name its
sections, and no free text may hold an address, a mail address or a long hex token (the scrubber's job). Exit 1 on any mismatch.
"""
import json
import os
import re
import subprocess
import sys

SECTIONS = ['## 1. Result', '## 2. Every tested setting', '## 3. The tablet during the run', '## 4. How the numbers were made', '## 5. Where to change things', '## 6. Questions for the reviewer', '## 7. Ready prompt']
LEAKS = [re.compile(r'[A-Za-z][A-Za-z0-9+.-]{1,15}://'), re.compile(r'[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}'), re.compile(r'\b[0-9a-fA-F]{16,}\b')]


def pct(x):
    return ('+' if x >= 0 else '') + '%.1f %%' % (100.0 * x)


def newest_pair():
    here = os.path.dirname(os.path.abspath(__file__))
    sys.path.insert(0, here)
    import optimizer_digest as d                                                    # the same clone finder as the digest
    clone = d.find_clone()
    if not clone:
        return None, None
    ref = d.REF
    d.git(clone, ['fetch', '-q', 'origin', '+refs/heads/main:' + ref], 90)
    rc, names = d.git(clone, ['ls-tree', '-r', '--name-only', ref, '--', 'optimizer/v2'])
    js = sorted(n for n in names.split('\n') if n.endswith('.json'))
    if rc != 0 or not js:
        return None, None
    _, j = d.git(clone, ['show', ref + ':' + js[-1]])
    _, m = d.git(clone, ['show', ref + ':' + js[-1][:-5] + '.md'])
    return j, m


def check(j, md):
    bad = []
    for s in SECTIONS:
        if s not in md:
            bad.append('the brief lacks section: ' + s)
    for dec in j.get('decisions', []):
        row = next((l for l in md.split('\n') if l.startswith('| `%s` |' % dec['id'])), None)
        if row is None:
            bad.append('decision %s is not in the brief' % dec['id'])
            continue
        if '| %s |' % dec['verdict'] not in row:
            bad.append('decision %s: verdict %s not in its row' % (dec['id'], dec['verdict']))
        if dec.get('n') and isinstance(dec.get('gain'), (int, float)) and pct(dec['gain']) not in row:
            bad.append('decision %s: gain %s not in its row' % (dec['id'], pct(dec['gain'])))
    texts = [j.get('note', ''), j.get('finalNote', '')] + [d.get('why', '') for d in j.get('decisions', [])] + j.get('events', []) + [s.get('note', '') for s in j.get('starts', [])]
    for t in texts + [md]:
        for rx in LEAKS:
            m = rx.search(t or '')
            if m:
                bad.append('possible leak in free text: %r' % m.group(0)[:40])
    return bad


def main(argv):
    if len(argv) > 1:
        jp = argv[1]
        mp = argv[2] if len(argv) > 2 else jp[:-5] + '.md'
        jt, mt = open(jp, encoding='utf-8').read(), open(mp, encoding='utf-8').read()
    else:
        jt, mt = newest_pair()
        if jt is None:
            print('no v2 report found (private clone missing, or no run sent yet)')
            return 2
    j = json.loads(jt)
    if j.get('kind') != 'kestrel-autotune' or j.get('version', 1) < 2:
        print('not a v2 Auto-tune file')
        return 2
    print('run %s | %s | %s | %s starts | %s decisions | final: %s' % (j.get('run'), j.get('mode'), j.get('status'), len([s for s in j.get('starts', []) if s.get('m')]), len(j.get('decisions', [])), j.get('final') or '(own settings)'))
    bad = check(j, mt)
    for b in bad:
        print('MISMATCH ' + b)
    print('OK: the brief matches the JSON' if not bad else '%d mismatch(es)' % len(bad))
    return 1 if bad else 0


if __name__ == '__main__':
    sys.exit(main(sys.argv))
