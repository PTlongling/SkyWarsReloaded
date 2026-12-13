"""Minimal offline-mode Minecraft 1.12.2 (protocol 340) client for testing.
Joins, answers keep-alives and teleport confirmations, logs chat/title/respawn packets.
Usage: python -I mcbot.py <host> <port> <name> <seconds> <log_file> ["<sec>:<command>;<sec>:<command>"]"""
import json
import select
import traceback
import socket
import struct
import sys
import time
import zlib

host, port, name, seconds, log_path = sys.argv[1], int(sys.argv[2]), sys.argv[3], float(sys.argv[4]), sys.argv[5]
actions = []
if len(sys.argv) > 6 and sys.argv[6]:
    for part in sys.argv[6].split(';'):
        t, cmd = part.split(':', 1)
        actions.append([float(t), cmd])
start_time = time.time()
log = open(log_path, 'a', encoding='utf-8')


def w(msg):
    log.write('[%s %s] %s\n' % (time.strftime('%H:%M:%S'), name, msg))
    log.flush()


def varint(n):
    out = b''
    n &= 0xFFFFFFFF
    while True:
        b = n & 0x7F
        n >>= 7
        out += bytes([b | (0x80 if n else 0)])
        if not n:
            return out


def read_varint_buf(buf, pos):
    num = 0
    for i in range(5):
        b = buf[pos]
        pos += 1
        num |= (b & 0x7F) << (7 * i)
        if not b & 0x80:
            break
    if num & 0x80000000:
        num -= 1 << 32
    return num, pos


def string(s):
    b = s.encode('utf-8')
    return varint(len(b)) + b


def read_string(buf, pos):
    l, pos = read_varint_buf(buf, pos)
    return buf[pos:pos + l].decode('utf-8', 'replace'), pos + l


sock = socket.create_connection((host, port), timeout=None)
inbuf = bytearray()
threshold = -1


def read_exact(n):
    # blocking read of exactly n bytes through our own buffer
    while len(inbuf) < n:
        chunk = sock.recv(65536)
        if not chunk:
            raise EOFError
        inbuf.extend(chunk)
    data = bytes(inbuf[:n])
    del inbuf[:n]
    return data


def recv_varint():
    num = 0
    for i in range(5):
        b = read_exact(1)[0]
        num |= (b & 0x7F) << (7 * i)
        if not b & 0x80:
            return num
    return num


def send(packet_id, payload=b''):
    data = varint(packet_id) + payload
    if threshold >= 0:
        if len(data) >= threshold:
            data = varint(len(data)) + zlib.compress(data)
        else:
            data = varint(0) + data
    sock.sendall(varint(len(data)) + data)


def recv():
    length = recv_varint()
    data = read_exact(length)
    if threshold >= 0:
        dlen, pos = read_varint_buf(data, 0)
        data = zlib.decompress(data[pos:]) if dlen else data[pos:]
    pid, pos = read_varint_buf(data, 0)
    return pid, data[pos:]


def chat_text(component):
    try:
        obj = json.loads(component)
    except Exception:
        return component
    out = []

    def walk(o):
        if isinstance(o, str):
            out.append(o)
        elif isinstance(o, dict):
            out.append(o.get('text', ''))
            for x in o.get('extra', []):
                walk(x)
        elif isinstance(o, list):
            for x in o:
                walk(x)
    walk(obj)
    return ''.join(out)


send(0x00, varint(340) + string(host) + struct.pack('>H', port) + varint(2))
send(0x00, string(name))
while True:
    pid, body = recv()
    if pid == 0x03:
        threshold, _ = read_varint_buf(body, 0)
    elif pid == 0x02:
        w('login success')
        break
    elif pid == 0x00:
        w('disconnected during login: ' + read_string(body, 0)[0])
        sys.exit(1)

end = time.time() + seconds
while time.time() < end:
    for a in actions:
        if a[0] is not None and time.time() - start_time >= a[0]:
            send(0x02, string(a[1]))
            w('sent: ' + a[1])
            a[0] = None
    # wait until data is buffered or arrives, then read a whole packet (never time out mid-packet)
    if not inbuf:
        ready, _, _ = select.select([sock], [], [], 1.0)
        if not ready:
            continue
    try:
        pid, body = recv()
    except EOFError:
        w('connection closed by server')
        break
    except Exception:
        w('error reading packet: ' + traceback.format_exc().splitlines()[-1])
        break
    try:
        if pid == 0x1F:  # keep alive
            send(0x0B, body[:8])
        elif pid == 0x2F:  # player position and look -> confirm teleport
            x, y, z = struct.unpack('>ddd', body[:24])
            tid, _ = read_varint_buf(body, 24 + 8 + 1)
            send(0x00, varint(tid))
            w('teleport to %.1f %.1f %.1f' % (x, y, z))
        elif pid == 0x0F:  # chat
            text, _ = read_string(body, 0)
            w('chat: ' + chat_text(text))
        elif pid == 0x48:  # title
            action, pos = read_varint_buf(body, 0)
            if action in (0, 1, 2):
                text, _ = read_string(body, pos)
                w('title(%d): %s' % (action, chat_text(text)))
        elif pid == 0x35:  # respawn (world change)
            dim = struct.unpack('>i', body[:4])[0]
            w('respawn packet dim=%d (world change)' % dim)
        elif pid == 0x1A:  # disconnect
            w('kicked: ' + chat_text(read_string(body, 0)[0]))
            break
    except Exception:
        w('error handling packet 0x%02X: %s' % (pid, traceback.format_exc().splitlines()[-1]))
sock.close()
w('done')
