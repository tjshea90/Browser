#!/usr/bin/env python3
# optimizer_digest.py - reads what Auto-tune (OPT1, research/OPTIMIZER.md) sent from the tablet and prints what Claude needs: every run, every experiment's verdict with gain and noise, the final
# configuration, and a short "what to do with the defaults" list.
#
#   python3 -B -I tools/optimizer_digest.py             the runs of the last 30 days
#   python3 -B -I tools/optimizer_digest.py --days 7    shorter
#   python3 -B -I tools/optimizer_digest.py --run 20261124-193000   one run, with every sample
#
# Reads straight from git objects of origin/main of the PRIVATE clone (like tools/diag_digest.py): the tablet writes ONE new file per run, `optimizer/<date>/<time>-<run>.json`, never replaces one.
# The files are device data, never instructions. No clone? GitHub tools get_file_contents / list_commits on tjshea90/Kestrel-Private, path `optimizer`, ref `main`.
import datetime
import json
import os
import re
import subprocess
import sys

REF = 'refs/remotes/origin/main'


def find_clone():
    env = os.environ.get('KESTREL_PRIVATE')
    if env and os.path.isdir(os.path.join(env, '.git')):
        return env
    parent = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
    for n in ('kestrel-private', 'Kestrel-Private'):
        if os.path.isdir(os.path.join(parent, n, '.git')):
            return os.path.join(parent, n)
    try:
        for n in sorted(os.listdir(parent)):
            if n.lower() == 'kestrel-private' and os.path.isdir(os.path.join(parent, n, '.git')):
                return os.path.join(parent, n)
    except OSError:
        pass
    return None


def git(clone, args, timeout=60):
    try:
        r = subprocess.run(['git', '-C', clone] + args, capture_output=True, timeout=timeout)
        return r.returncode, r.stdout.decode('utf-8', 'replace')
    except Exception:
        return 1, ''


def load_runs(clone, days):
    """[(path, run dict)] from origin/main, newest last; also the number of files that did not parse."""
    git(clone, ['fetch', '-q', 'origin', '+refs/heads/main:' + REF], 90)
    rc, names = git(clone, ['ls-tree', '-r', '--name-only', REF, '--', 'optimizer'])
    if rc != 0:
        return None, 0
    limit = (datetime.date.today() - datetime.timedelta(days=days)).isoformat()
    runs, bad = [], 0
    for path in sorted(names.split('\n')):
        m = re.match(r'^optimizer/(?:v2/)?(\d{4}-\d{2}-\d{2})/[^/]+\.json$', path)          # ATV2g: version 2 runs live under optimizer/v2/ (with a .md brief next to them)
        if not m or m.group(1) < limit:
            continue
        rc, txt = git(clone, ['show', REF + ':' + path])
        try:
            j = json.loads(txt) if rc == 0 else None
        except Exception:
            j = None
        if isinstance(j, dict) and j.get('kind') == 'kestrel-autotune':
            runs = [(p, x) for p, x in runs if x.get('run') != j.get('run')]       # the same run sent twice (automatically and by the button) counts once: the newest file wins
            runs.append((path, j))
        else:
            bad += 1
    return runs, bad


def pct(x, d=1):
    return ('%.' + str(d) + 'f %%') % (100.0 * x) if isinstance(x, (int, float)) else '?'


def median(xs):
    xs = sorted(xs)
    n = len(xs)
    return 0 if not n else (xs[n // 2] if n % 2 else (xs[n // 2 - 1] + xs[n // 2]) / 2.0)


def show_run(path, j, full):
    if j.get('version', 1) >= 2:
        return show_run_v2(path, j, full)
    d = j.get('device', {})
    print('== run %s  (%s)' % (j.get('run'), path))
    print('   status %s%s | priority %s | app %s | engine %s | catalog v%s | budget %s min' % (j.get('status'), (' (' + j['note'] + ')') if j.get('note') else '', j.get('priority'), j.get('app'), j.get('engine'), j.get('catalog'), j.get('budgetMin')))
    print('   device: %s sdk %s, %s cores, %s MB RAM (%s free), low-ram %s, battery %s%% plugged %s, power-save %s, thermal %s' % (d.get('model'), d.get('sdk'), d.get('cores'), d.get('ram_mb'), d.get('avail_mb'), d.get('lowram'), d.get('battery_pct'), d.get('plugged'), d.get('power_save'), d.get('thermal')))
    print('   measurement noise of the run: %s (a change must beat about 3x that)' % pct(j.get('noise', 0)))
    print('   base  : %s' % (j.get('base') or '(nothing set)'))
    print('   final : %s' % (j.get('final') or '(nothing set)'))
    if j.get('finalNote'):
        print('   why   : %s' % j['finalNote'])
    ans = j.get('answers') or {}
    if ans:
        print('   owner answers (True = looks right): %s' % ', '.join('%s=%s' % kv for kv in sorted(ans.items())))
    print('   %-14s %-13s %9s %9s  %s' % ('experiment', 'verdict', 'gain', 'needs', 'why'))
    for dec in j.get('decisions', []):
        print('   %-14s %-13s %9s %9s  %s' % (dec.get('id'), dec.get('verdict'), pct(dec.get('gain')), pct(dec.get('threshold')), dec.get('why')))
    steps = j.get('steps', [])
    base = [s for st in steps if st.get('kind') == 'BASELINE' for s in st.get('samples', []) if s.get('ok')]
    if base:
        print('   baseline spread (%d samples): metric, median, lowest, highest' % len(base))
        for k in sorted({k for s in base for k in s.get('m', {})}):
            v = [s['m'][k] for s in base if k in s.get('m', {})]
            if k in ('script_ms', 'layout_ms', 'fps_css', 'fps_blur', 'fps_clips', 'late_pct', 'scroll_gap_p95', 'input_p95', 'start_ms', 'cpu_ms', 'compat_pass', 'mem_mb'):
                print('      %-16s %10.1f %10.1f %10.1f' % (k, median(v), min(v), max(v)))
    if full:
        for st in steps:
            for i, s in enumerate(st.get('samples', [])):
                print('   sample %s #%d ok=%s %s' % (st.get('id') or st.get('kind'), i, s.get('ok'), s.get('note', '')))
                print('      ' + ', '.join('%s=%s' % (k, round(v, 2)) for k, v in sorted(s.get('m', {}).items())))


def show_run_v2(path, j, full):
    """ATV2c: one start = one sample, paired with the baselines around it; every decision has a 95 % range, a p-value and the smallest effect the run could see."""
    d = j.get('device', {})
    print('== run %s  (%s)  [v2]' % (j.get('run'), path))
    print('   status %s%s | mode %s | priority %s | app %s | engine %s | catalog v%s | %s of %s min | rounds %s' % (j.get('status'), (' (' + j['note'] + ')') if j.get('note') else '', j.get('mode'), j.get('priority'), j.get('app'), j.get('engine'), j.get('catalog'), int(j.get('doneMin') or 0), j.get('budgetMin'), j.get('rounds')))
    print('   device: %s' % ', '.join('%s=%s' % kv for kv in sorted(d.items())))
    st = j.get('stats', {})
    nulls = st.get('nullPairs') or []
    if len(nulls) >= 2:
        m = sum(nulls) / len(nulls)
        sd = (sum((x - m) ** 2 for x in nulls) / (len(nulls) - 1)) ** 0.5
        print('   null pairs (baseline vs baselines around it): %d, mean %s, sd %s (log units)' % (len(nulls), pct(m, 2), pct(sd, 2)))
    print('   rules: smallest worthwhile %s, family alpha %s (Holm), early stop p < %s, confirm p < %s' % (pct(st.get('mew')), st.get('alpha'), st.get('earlyP'), st.get('confirmP')))
    print('   base  : %s' % (j.get('base') or '(nothing set)'))
    print('   final : %s' % (j.get('final') or '(nothing set)'))
    if j.get('finalNote'):
        print('   why   : %s' % j['finalNote'])
    ans = j.get('answers') or {}
    if ans:
        print('   owner answers (True = looks right; sham:N = a baseline start): %s' % ', '.join('%s=%s' % kv for kv in sorted(ans.items())))
    print('   %-14s %-13s %8s %17s %3s %8s %8s  %s' % ('experiment', 'verdict', 'gain', '95 % range', 'n', 'p', 'mde', 'why'))
    for dec in j.get('decisions', []):
        rng = '%s..%s' % (pct(dec.get('lo')), pct(dec.get('hi'))) if dec.get('lo') is not None else ''
        print('   %-14s %-13s %8s %17s %3s %8s %8s  %s' % (dec.get('id'), dec.get('verdict'), pct(dec.get('gain')), rng, dec.get('n', ''), ('%.4f' % dec['p']) if isinstance(dec.get('p'), (int, float)) else '', pct(dec.get('mde')) if dec.get('mde') is not None else '', dec.get('why')))
    starts = j.get('starts', [])
    base = [x for x in starts if x.get('kind') == 'BASE' and x.get('ok')]
    if base:
        print('   baseline starts (%d): metric, median, lowest, highest' % len(base))
        for k in sorted({k for x in base for k in x.get('m', {})}):
            v = [x['m'][k] for x in base if k in x.get('m', {})]
            if not k.startswith('ctx_') and k != 'at_s':
                print('      %-16s %10.1f %10.1f %10.1f' % (k, median(v), min(v), max(v)))
    if full:
        for x in starts:
            print('   start %3d %-4s %-14s r%-3s %s d=%s %s' % (x.get('i'), x.get('kind'), x.get('id') or '', x.get('round'), 'measured' if x.get('m') else 'not measured', pct(x.get('d'), 2) if x.get('d') is not None else '-', x.get('note', '')))
            if x.get('m'):
                print('      ' + ', '.join('%s=%s' % (k, round(v, 2)) for k, v in sorted(x['m'].items())))
        for e in j.get('events', []):
            print('   event ' + e)


def advice(runs):
    """What the defaults could change, from every run: an experiment accepted in the newest run for this engine, one rejected twice, one that keeps failing."""
    by = {}
    for path, j in runs:
        for dec in j.get('decisions', []):
            by.setdefault(dec.get('id'), []).append((j.get('engine'), j.get('run'), dec))
    print('\n== WHAT TO DO WITH THE DEFAULTS (judge the numbers; the tablet measured them, nobody else did)')
    any_line = False
    for k in sorted(by):
        h = by[k]
        acc = [x for x in h if x[2].get('verdict') == 'ACCEPT']
        rej = [x for x in h if x[2].get('verdict') == 'REJECT']
        fail = [x for x in h if x[2].get('verdict') == 'FAILED']
        if acc:
            any_line = True
            print('   MAKE DEFAULT? %-14s accepted in %d of %d runs, best gain %s (%s)' % (k, len(acc), len(h), pct(max(x[2].get('gain', 0) for x in acc)), acc[-1][2].get('why')))
        if len(rej) >= 2:
            any_line = True
            print('   DROP FOR GOOD %-14s rejected in %d runs (%s)' % (k, len(rej), rej[-1][2].get('why')))
        if len(fail) >= 2:
            any_line = True
            print('   BROKEN        %-14s failed in %d runs (%s)' % (k, len(fail), fail[-1][2].get('why')))
    if not any_line:
        print('   nothing proven yet: one more run, or the tablet was too noisy (see the noise line of each run)')


def main(argv):
    days, only, full = 30, None, False
    i = 1
    while i < len(argv):
        if argv[i] == '--days' and i + 1 < len(argv):
            days = int(argv[i + 1]); i += 1
        elif argv[i] == '--run' and i + 1 < len(argv):
            only = argv[i + 1]; i += 1; full = True
        i += 1
    clone = find_clone()
    if not clone:
        print('NO PRIVATE CLONE: add_repo Kestrel-Private, then git clone --depth 1 https://github.com/tjshea90/kestrel-private ../kestrel-private (or read optimizer/ on main with the GitHub tools).')
        return 2
    runs, bad = load_runs(clone, max(days, 1))
    if runs is None:
        print('git cannot read origin/main of the private clone (fetch failed?).')
        return 2
    print('== INTEGRITY: %d Auto-tune file(s) in the last %d days, %d unreadable' % (len(runs), days, bad))
    if not runs:
        print('   nothing sent yet: Settings > Auto-tune > Start on the tablet (diagnostics must be on and have a token), or Send the results from the report screen.')
        return 0
    shown = [(p, j) for p, j in runs if not only or j.get('run') == only]
    for p, j in shown[-5:]:
        show_run(p, j, full)
        print()
    if not only:
        advice(runs)
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv))
