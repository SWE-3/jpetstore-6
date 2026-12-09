# 파일 개요: 외부 공개용 문지기. 접속 암호 확인, /jpetstore만 전달, AI 호출 하루 횟수 제한.
# 환경변수: GATE_PASSWORD(필수), GATE_USER(기본 jpet), AI_DAILY_LIMIT(기본 50), PORT(기본 10000)
# shortcut: 횟수는 컨테이너 메모리에 보관되어 재시작 시 초기화, 장기 운영 시 DB 저장으로 교체
import base64, datetime, hmac, http.client, os, sys, threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

USER = os.environ.get('GATE_USER', 'jpet')
PASSWORD = os.environ.get('GATE_PASSWORD', '')
if not PASSWORD:
    sys.exit('GATE_PASSWORD가 없어 시작하지 않습니다.')
TOKEN = 'Basic ' + base64.b64encode(f'{USER}:{PASSWORD}'.encode()).decode()
LIMIT = int(os.environ.get('AI_DAILY_LIMIT', '50'))
AI_POSTS = ('/jpetstore/adopt/conditions', '/jpetstore/adopt/photo/compose', '/jpetstore/adopt/care-plan/generate')
used = {}
lock = threading.Lock()


def take():
    with lock:
        today = str(datetime.date.today())
        if used.get(today, 0) >= LIMIT:
            return False
        used.clear()
        used[today] = used.get(today, 0) + 1
        return True


class Gate(BaseHTTPRequestHandler):
    protocol_version = 'HTTP/1.1'
    timeout = 120

    def reply(self, status, text, extra=()):
        body = text.encode()
        self.send_response(status)
        for k, v in extra:
            self.send_header(k, v)
        self.send_header('Content-Type', 'text/plain; charset=utf-8')
        self.send_header('Content-Length', str(len(body)))
        self.send_header('Connection', 'close')
        self.end_headers()
        self.wfile.write(body)
        self.close_connection = True

    def body(self):
        if 'chunked' in self.headers.get('Transfer-Encoding', '').lower():
            out = b''
            while True:
                size = int(self.rfile.readline().split(b';')[0], 16)
                if size == 0:
                    while self.rfile.readline().strip():
                        pass
                    return out
                out += self.rfile.read(size)
                self.rfile.readline()
                if len(out) > 25_000_000:
                    raise ValueError('too large')
        size = int(self.headers.get('Content-Length') or 0)
        if size > 25_000_000:
            raise ValueError('too large')
        return self.rfile.read(size)

    def forward(self):
        path = self.path.split('?')[0]
        if path == '/healthz':  # Render 상태 확인용
            return self.reply(200, 'ok')
        if not hmac.compare_digest(self.headers.get('Authorization', '').encode(), TOKEN.encode()):
            return self.reply(401, '암호가 필요합니다.', [('WWW-Authenticate', 'Basic realm="JPetAIdopt", charset="UTF-8"')])
        if path == '/':
            return self.reply(302, '', [('Location', '/jpetstore/')])
        low = path.lower()
        if not (path == '/jpetstore' or path.startswith('/jpetstore/')) or any(x in low for x in ('..', '%2e', '%2f', '\\', '//')):
            return self.reply(404, '없는 주소입니다.')
        try:
            data = self.body()
        except ValueError:
            return self.reply(413, '요청이 너무 큽니다.')
        # ';jsessionid=' 같은 경로 매개변수로 제한을 피하지 못하게 제거 후 비교
        clean = '/'.join(p.split(';')[0] for p in path.split('/')).rstrip('/')
        if self.command == 'POST' and ('%' in clean or clean in AI_POSTS) and not take():
            return self.reply(429, f'오늘의 AI 사용 한도({LIMIT}회)를 모두 썼습니다.')
        headers = {k: v for k, v in self.headers.items()
                   if k.lower() not in ('authorization', 'connection', 'content-length', 'transfer-encoding', 'accept-encoding')}
        if data or self.command == 'POST':
            headers['Content-Length'] = str(len(data))
        conn = http.client.HTTPConnection('127.0.0.1', 8080, timeout=180)
        try:
            conn.request(self.command, self.path, body=data or None, headers=headers)
            res = conn.getresponse()
            out = res.read()
        except OSError:
            return self.reply(502, '앱 서버가 아직 시작 중이거나 응답하지 않습니다. 잠시 뒤 다시 시도해 주세요.')
        finally:
            conn.close()
        self.send_response(res.status)
        host = self.headers.get('Host', '')
        for k, v in res.getheaders():
            if k.lower() in ('transfer-encoding', 'connection', 'content-length', 'server', 'date'):
                continue
            if k.lower() == 'location':
                v = v.replace(f'http://{host}', f'https://{host}')
            self.send_header(k, v)
        self.send_header('Content-Length', str(len(out)))
        self.end_headers()
        if self.command != 'HEAD':
            self.wfile.write(out)

    do_GET = do_POST = do_HEAD = forward


ThreadingHTTPServer(('0.0.0.0', int(os.environ.get('PORT', '10000'))), Gate).serve_forever()
