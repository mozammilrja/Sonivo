"""Prints the number of unit tests per suite and every failure from the last run."""
import glob, html, os, re, sys
root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
total = bad = left = 0
for p in sorted(glob.glob(root + '/**/build/test-results/**/TEST-*.xml', recursive=True)):
    s = open(p, encoding='utf-8').read()
    n, skipped, fails, errors = map(int, re.search(r'tests="(\d+)" skipped="(\d+)" failures="(\d+)" errors="(\d+)"', s).groups())
    total += n - skipped; left += skipped; bad += fails + errors
    print(f"{'FAIL' if fails + errors else 'ok  '} {n - skipped:3} {re.search(r'testsuite name=.([^ ]+). ', s)[1]}" + (f' ({skipped} skipped)' if skipped else ''))
    for m in re.finditer(r'<testcase name="([^"]+)"[^>]*>\s*<failure message="([^"]*)"[^>]*>(.*?)</failure>', s, re.S):
        at = next((l.strip() for l in m[3].splitlines() if 'com.sonivo' in l and 'Test' in l), '')
        print('      ', html.unescape(m[1]), '|', html.unescape(m[2])[:260], '|', at)
print(f'{total} tests, {bad} failed' + (f', {left} skipped' if left else '')); sys.exit(bad > 0 or total == 0)
