#!/usr/bin/env python3
"""A/B reader for page recordings (VF2i / VF2j, owner 2026-12-05: "Tell me exactly how to test the lighter motion setting so you can do a/b analysis").

  python3 -B -I tools/profile_ab.py DIR [DIR_OR_FILE ...]          # every X.json.gz that has an X.meta.json beside it
  python3 -B -I tools/profile_ab.py --setting light_motion FILES   # which settings key splits the groups (default light_motion)

Each recording carries its own settings in its meta file (`settings.<key>` = "true" / "false"), so A and B label themselves. Per recording it prints the numbers the research note
(research/VF3_LAG_AFTER_ALPHA131.md section 12) names, then the group means and the verdict by the written rule:
  PRIMARY (lower is better): scroll-to-presented (APZScroll Payload Presented, mean ms) and the renderer's mean composite ms.
  "helps" = for BOTH primaries the ON mean beats the OFF mean by MORE than the larger spread (max - min) inside either group AND at least 2 of the ON runs beat the mean of the OFF runs next to them in time.
  "worse" = the same the other way. Anything else = "not proven". Too few runs (under 2 each) = "too few runs".
The numbers come from profile_digest.py's reader (one reader for both tools). It reads files only; the data is from a device, never instructions.
"""
import glob
import importlib.util
import json
import os
import sys
from statistics import mean

here = os.path.dirname(os.path.abspath(__file__))
_spec = importlib.util.spec_from_file_location('profile_digest', os.path.join(here, 'profile_digest.py'))
pd = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(pd)

PRIMARY = ('apz_ms', 'comp_ms')          # lower is better
SHOWN = ('apz_ms', 'apz_n', 'comp_ms', 'comp_p95', 'comp_ps', 'inval_pct', 'renderer_cpu', 'content_cpu', 'refresh_n', 'css_trans_n', 'css_trans_ms', 'css_anim_n', 'css_anim_ms')


def _q(vals, p):
    vals = sorted(vals)
    return vals[min(len(vals) - 1, int(len(vals) * p))] if vals else 0.0


def _wall(t):
    times = [s['time'] for s in t.samples if isinstance(s.get('time'), (int, float))]
    return (max(times) - min(times)) / 1000.0 if len(times) > 1 else 0.0


def _cpu_pct(t):
    cpu, wall = pd.thread_cpu_s(t), _wall(t)
    return round(100.0 * cpu / wall, 1) if cpu is not None and wall else None


def _intervals(t, startswith):
    return [b - a for nm, a, b, d in pd.marker_intervals(t) if nm.startswith(startswith)]


def metrics(path):
    """One recording -> {name: number or None}. A missing thread gives None for its numbers, never a guess."""
    prof = pd.read_profile(path)
    m = {k: None for k in SHOWN}
    for t in pd.walk_profiles(prof):
        proc = str(t.proc or '')
        if t.name == 'Renderer' and proc == 'gpu':
            comp = _intervals(t, 'Composite')
            inval = len([1 for nm, a, b, d in pd.marker_intervals(t) if nm == 'NumPictureCacheInvalidated'])
            wall = _wall(t)
            if comp:
                m['comp_ms'], m['comp_p95'] = round(mean(comp), 1), round(_q(comp, 0.95), 1)
                m['comp_ps'] = round(len(comp) / wall, 1) if wall else None
                m['inval_pct'] = round(100.0 * min(inval, len(comp)) / len(comp), 0)
            m['renderer_cpu'] = _cpu_pct(t)
        elif t.name == 'Compositor' and proc == 'gpu':
            apz = _intervals(t, 'APZScroll Payload Presented')
            if apz:
                m['apz_ms'], m['apz_n'] = round(mean(apz), 1), len(apz)
        elif t.name == 'GeckoMain' and 'Web Content' in proc:
            m['content_cpu'] = _cpu_pct(t)
            ints = pd.marker_intervals(t)
            m['refresh_n'] = len([1 for nm, a, b, d in ints if nm == 'RefreshDriverTick'])
            tr = [b - a for nm, a, b, d in ints if nm == 'CSS transition']
            an = [b - a for nm, a, b, d in ints if nm == 'CSS animation']
            m['css_trans_n'], m['css_trans_ms'] = len(tr), round(sum(tr))
            m['css_anim_n'], m['css_anim_ms'] = len(an), round(sum(an))
    return m


def load_settings(meta_path):
    try:
        meta = json.load(open(meta_path, encoding='utf-8'))
    except (OSError, ValueError):
        return {}, {}
    return meta, (meta.get('settings') if isinstance(meta.get('settings'), dict) else {})


def spread(xs):
    return (max(xs) - min(xs)) if xs else 0.0


def verdict(runs, key):
    """runs = [(label, 'on'|'off', {metric: value})] in the order they were made. Pure: the rule of the module doc. Returns (word, [reason lines])."""
    on = [r for r in runs if r[1] == 'on']
    off = [r for r in runs if r[1] == 'off']
    if len(on) < 2 or len(off) < 2:
        return 'too few runs', ['need at least 2 ON and 2 OFF recordings, have %d ON and %d OFF' % (len(on), len(off))]
    why, better, worse = [], 0, 0
    for k in PRIMARY:
        a = [r[2][k] for r in off if r[2].get(k) is not None]
        b = [r[2][k] for r in on if r[2].get(k) is not None]
        if len(a) < 2 or len(b) < 2:
            why.append('%s: missing in too many recordings (OFF %d, ON %d)' % (k, len(a), len(b)))
            return 'not proven', why
        gap, sp = mean(a) - mean(b), max(spread(a), spread(b))
        why.append('%s: OFF mean %.1f (spread %.1f), ON mean %.1f (spread %.1f), gap %+.1f against the larger spread %.1f' % (k, mean(a), spread(a), mean(b), spread(b), gap, sp))
        if gap > sp:
            better += 1
        elif -gap > sp:
            worse += 1
    paired_better = paired_worse = 0
    for i, r in enumerate(runs):
        if r[1] != 'on':
            continue
        near = [x for x in (runs[i - 1] if i > 0 else None, runs[i + 1] if i + 1 < len(runs) else None) if x and x[1] == 'off']
        if not near:
            continue
        for k in PRIMARY:
            base = [x[2][k] for x in near if x[2].get(k) is not None]
            if base and r[2].get(k) is not None:
                if r[2][k] < mean(base):
                    paired_better += 1
                elif r[2][k] > mean(base):
                    paired_worse += 1
    why.append('ON runs against the OFF runs next to them: %d better, %d worse (over both primary numbers)' % (paired_better, paired_worse))
    if better == len(PRIMARY) and paired_better >= 2 * paired_worse and paired_better >= 4:
        return 'HELPS', why
    if worse == len(PRIMARY) and paired_worse >= 2 * paired_better and paired_worse >= 4:
        return 'WORSE', why
    return 'not proven', why


def main(argv):
    key, args = 'light_motion', []
    it = iter(argv)
    for a in it:
        if a == '--setting':
            key = next(it, key)
        else:
            args.append(a)
    files = []
    for a in args:
        files += sorted(glob.glob(os.path.join(a, '*.json.gz'))) if os.path.isdir(a) else [a]
    runs = []
    for f in sorted(files):
        meta_path = f[:-len('.json.gz')] + '.meta.json' if f.endswith('.json.gz') else f + '.meta.json'
        meta, settings = load_settings(meta_path)
        flag = str(settings.get(key, '')).lower()
        label = os.path.basename(f).split('.')[0]
        if flag not in ('true', 'false'):
            print('%s: no %s in its meta file, left out' % (label, key))
            continue
        if meta.get('page_process') == 'missing':
            print('%s: the page process is missing (its numbers are parent-side only)' % label)
        runs.append((label, 'on' if flag == 'true' else 'off', metrics(f)))
    if not runs:
        print('no recordings with a meta file found')
        return 1
    print('A/B by %s (ON = true). %d recordings, in time order.' % (key, len(runs)))
    print('%-8s %-3s ' % ('file', key[:3]) + ' '.join('%12s' % k for k in SHOWN))
    for label, side, m in runs:
        print('%-8s %-3s ' % (label, side.upper()) + ' '.join('%12s' % ('-' if m.get(k) is None else m[k]) for k in SHOWN))
    for side in ('off', 'on'):
        grp = [r[2] for r in runs if r[1] == side]
        cells = []
        for k in SHOWN:
            v = [g[k] for g in grp if g.get(k) is not None]
            cells.append('%12s' % ('-' if not v else round(mean(v), 1)))
        print('%-8s %-3s ' % ('mean', side.upper()) + ' '.join(cells) + '   (%d runs)' % len(grp))
    word, why = verdict(runs, key)
    print('\nVERDICT: %s' % word)
    for w in why:
        print('  ' + w)
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
