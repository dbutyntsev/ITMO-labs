"""Integration test against the actual supplied FastCGI library (no Apache needed)."""
import json, socket, struct, subprocess, time
from pathlib import Path
ROOT = Path(__file__).resolve().parents[1]

def record(kind, data=b''):
    return struct.pack('!BBHHBB', 1, kind, 1, len(data), 0, 0) + data

def length(n):
    return bytes([n]) if n < 128 else struct.pack('!I', n | 0x80000000)

def read_exact(sock, n):
    result = b''
    while len(result) < n:
        part = sock.recv(n-len(result))
        if not part: raise RuntimeError('Unexpected EOF')
        result += part
    return result

def request(port, query, cookie='', method='GET'):
    params = {'REQUEST_METHOD':method, 'QUERY_STRING':query, 'HTTP_COOKIE':cookie,
              'SERVER_PROTOCOL':'HTTP/1.1', 'SCRIPT_NAME':'/fcgi-bin/check', 'CONTENT_LENGTH':'0'}
    encoded = b''
    for key, value in params.items():
        k, v = key.encode(), value.encode()
        encoded += length(len(k)) + length(len(v)) + k + v
    with socket.create_connection(('127.0.0.1',port),timeout=4) as s:
        s.sendall(record(1,struct.pack('!HB5x',1,0))+record(4,encoded)+record(4)+record(5))
        output = b''
        while True:
            version, kind, rid, size, padding, _ = struct.unpack('!BBHHBB',read_exact(s,8))
            data = read_exact(s,size); read_exact(s,padding)
            if kind == 6: output += data
            if kind == 3: break
    head, body = output.split(b'\r\n\r\n',1)
    headers = dict(line.decode().split(': ',1) for line in head.split(b'\r\n'))
    assert int(headers['Content-Length']) == len(body)
    return headers, json.loads(body)

def main():
    with socket.socket() as sock:
        sock.bind(('127.0.0.1',0)); port=sock.getsockname()[1]
    process = subprocess.Popen(['java',f'-DFCGI_PORT={port}','-cp','backend/build:backend/fastcgi-lib.jar','Main'],cwd=ROOT)
    try:
        for _ in range(50):
            try:
                h,b=request(port,'action=history'); break
            except ConnectionRefusedError: time.sleep(.1)
        else: raise RuntimeError('Server did not start')
        assert b['results']==[]
        cookie=h['Set-Cookie'].split(';')[0]
        for query,hit in [('x=1&y=1&r=2',True),('x=-1&y=0.50001&r=2',False),('x=1&y=-2&r=2',True),('x=0&y=%2B1&r=1',True)]:
            h,b=request(port,query,cookie); assert h['Status']=='200 OK' and b['results'][-1]['hit']==hit
            assert b['results'][-1]['elapsedNs']>=0 and b['results'][-1]['time']>0
        for query in ['x=1&y=5&r=2','x=1&y=-3&r=2','x=1&y=NaN&r=2','x=1&y=1&r=2.1','x=6&y=1&r=2','x=1&x=2&y=1&r=2','x=1&y=1','x=1&y=1&r=%ZZ','action=unknown','x=1&y=1&r=2&foo=3']:
            h,b=request(port,query,cookie); assert h['Status']=='400 Bad Request' and not b['ok'],query
        h,b=request(port,'x=1&y=1&r=2',cookie,'POST'); assert h['Status']=='405 Method Not Allowed'
        h,b=request(port,'action=history',cookie); assert len(b['results'])==4
        h,b=request(port,'action=history'); assert b['results']==[]
        h,b=request(port,'action=clear',cookie); assert b['results']==[]
        h,b=request(port,'action=history',cookie); assert b['results']==[]
        print('FastCGI integration OK: 20 requests, history, cookies, validation, GET-only, clear')
    finally:
        process.terminate(); process.wait(timeout=5)
if __name__=='__main__': main()
