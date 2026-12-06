#!/usr/bin/env python3
"""Self-test of the decision rule of tools/profile_ab.py (VF2i-3): the verdict is a pure function of the per-recording numbers. Exit 0 = every check passed."""
import importlib.util
import os
import sys

here = os.path.dirname(os.path.abspath(__file__))
spec = importlib.util.spec_from_file_location('profile_ab', os.path.join(here, 'profile_ab.py'))
ab = importlib.util.module_from_spec(spec)
spec.loader.exec_module(ab)

fails = []


def check(name, cond):
    if not cond:
        fails.append(name)
        print('FAIL', name)


def run(label, side, apz, comp):
    return (label, side, {'apz_ms': apz, 'comp_ms': comp})


# the real 2026-12-05 recordings (OFF OFF ON OFF ON OFF ON): no difference beyond the spread
real = [run('a', 'off', 113.8, 20.1), run('b', 'off', 116.0, 22.3), run('c', 'on', 110.5, 22.8), run('d', 'off', 110.7, 21.0),
        run('e', 'on', 115.1, 24.5), run('f', 'off', 108.1, 25.2), run('g', 'on', 115.1, 24.6)]
check('the real Lighter motion runs are not proven', ab.verdict(real, 'light_motion')[0] == 'not proven')

# a clear, consistent gain
good = [run('a', 'off', 150, 40), run('b', 'on', 100, 25), run('c', 'off', 152, 41), run('d', 'on', 101, 24), run('e', 'off', 149, 39), run('f', 'on', 99, 26)]
check('a clear gain in both numbers, in every pair, HELPS', ab.verdict(good, 'x')[0] == 'HELPS')

# the same gap the wrong way
bad = [run(r[0], 'on' if r[1] == 'off' else 'off', r[2]['apz_ms'], r[2]['comp_ms']) for r in good]
check('the same gap the other way is WORSE', ab.verdict(bad, 'x')[0] == 'WORSE')

# a gap that is smaller than the noise inside a group is never a result
noisy = [run('a', 'off', 100, 20), run('b', 'on', 96, 19), run('c', 'off', 130, 30), run('d', 'on', 99, 20), run('e', 'off', 101, 21), run('f', 'on', 97, 19)]
check('a gap inside the noise is not proven', ab.verdict(noisy, 'x')[0] == 'not proven')

# one primary number better and the other not: not proven
mixed = [run('a', 'off', 150, 40), run('b', 'on', 100, 41), run('c', 'off', 152, 40), run('d', 'on', 101, 39), run('e', 'off', 149, 41), run('f', 'on', 99, 40)]
check('only one of the two primary numbers better is not proven', ab.verdict(mixed, 'x')[0] == 'not proven')

# too few
check('under two runs of a side says so', ab.verdict([run('a', 'off', 1, 1), run('b', 'on', 1, 1), run('c', 'off', 1, 1)], 'x')[0] == 'too few runs')

# a number missing from the recordings
miss = [('a', 'off', {'apz_ms': None, 'comp_ms': 1}), ('b', 'on', {'apz_ms': None, 'comp_ms': 1}), ('c', 'off', {'apz_ms': 1, 'comp_ms': 1}), ('d', 'on', {'apz_ms': 1, 'comp_ms': 1})]
check('a missing number never becomes a result', ab.verdict(miss, 'x')[0] == 'not proven')

check('spread is max minus min', ab.spread([3, 9, 5]) == 6 and ab.spread([]) == 0.0)
sys.exit(1 if fails else 0)
