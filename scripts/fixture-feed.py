"""Local stand-in for an authorised Osho World feed: same JSON shapes, synthesised tones as audio. For testing staging builds only.
Usage: [RATE=bytes per second] python3 scripts/fixture-feed.py [port]   then: adb reverse tcp:8787 tcp:8787"""
import json, os, re, sys, time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, unquote, urlparse
RAW = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), 'provider/mock/src/main/res/raw')
AUDIO = open(os.path.join(RAW, 'sample_a.m4a'), 'rb').read()
SERIES = {lang: [dict(slug=f'{lang}-{i}', title=f'{name} {i:02}', image=None, count=12) for i in range(1, 21)] for lang, name in (('hindi', 'परीक्षण शृंखला'), ('english', 'Test Series'))}

class Handler(BaseHTTPRequestHandler):
    protocol_version = 'HTTP/1.1'
    def log_message(self, *a): print(self.command, self.path, self.headers.get('Range', ''), flush=True)
    def send(self, code, body, kind='application/json', **extra):
        self.send_response(code); self.send_header('Content-Type', kind); self.send_header('Content-Length', str(len(body)))
        for k, v in extra.items(): self.send_header(k.replace('_', '-'), v)
        self.end_headers()
        rate = int(os.environ.get('RATE', '0')) if kind == 'audio/mp4' else 0  # bytes per second, to imitate a slow line
        if not rate: self.wfile.write(body); return
        for i in range(0, len(body), rate // 4): self.wfile.write(body[i:i + rate // 4]); self.wfile.flush(); time.sleep(.25)
    def do_GET(self):
        u = urlparse(self.path); page = int(parse_qs(u.query).get('page', ['1'])[0]); p = unquote(u.path)
        if p.startswith('/media/'):
            m = re.match(r'bytes=(\d+)-(\d*)', self.headers.get('Range', ''))
            if not m: return self.send(200, AUDIO, 'audio/mp4', Accept_Ranges='bytes')
            a = int(m[1]); b = min(int(m[2] or len(AUDIO) - 1), len(AUDIO) - 1)
            if a >= len(AUDIO): return self.send(416, b'')
            return self.send(206, AUDIO[a:b + 1], 'audio/mp4', Content_Range=f'bytes {a}-{b}/{len(AUDIO)}')
        track = lambda slug, i: dict(slug=f'{slug}-t{i}', title=f'Test tone {i:02}', duration='00:03:00', audio_index=i, file=f'/media/{slug}-{i}.m4a')
        if m := re.fullmatch(r'/feed/audio/series-home/(hindi|english)', p): out = dict(total=20, items=SERIES[m[1]][(page - 1) * 16:page * 16])
        elif m := re.fullmatch(r'/feed/audio/series/((hindi|english)-\d+)', p): out = dict(total=12, categoryData=dict(slug=m[1], title=m[1], language=m[2]), listData=[track(m[1], i) for i in range(1, 13)][(page - 1) * 10:page * 10])
        elif m := re.fullmatch(r'/feed/audio/item/(.+)-t(\d+)', p): out = track(m[1], int(m[2]))
        else: return self.send(404, b'{}')
        self.send(200, json.dumps(out).encode())

port = int(sys.argv[1]) if len(sys.argv) > 1 else 8787
ThreadingHTTPServer(('127.0.0.1', port), Handler).serve_forever()
