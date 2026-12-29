"""Loopback-only Minecraft frame counter for the disposable repairs suite."""
import io
import socket
import threading
import sys
import time
import zlib


def varint(stream):
    value = 0
    for i in range(5):
        b = stream.read(1)
        if not b:
            raise EOFError
        value |= (b[0] & 127) << (7 * i)
        if b[0] < 128:
            return value
    raise ValueError("invalid VarInt")


def pump(src, dst, direction, state):
    try:
        forward(src, dst, direction, state)
    except (ConnectionResetError, BrokenPipeError) as exc:
        if (state['id'] != 2 and len(sys.argv) == 1) or not state['play']:
            raise
        print("Final session ended", direction, exc, file=sys.stderr)


def forward(src, dst, direction, state):
    with src.makefile('rb') as stream:
        while True:
            prefix = bytearray()
            while not prefix or prefix[-1] & 128:
                b = stream.read(1)
                if not b:
                    dst.shutdown(socket.SHUT_WR)
                    return
                prefix.extend(b)
            n = varint(io.BytesIO(prefix))
            data = stream.read(n)
            if len(data) != n:
                raise EOFError
            if state['compressed']:
                buf = io.BytesIO(data)
                raw = varint(buf)
                packet = zlib.decompress(buf.read()) if raw else buf.read()
                assert not raw or len(packet) == raw
            else:
                packet = data
            body = io.BytesIO(packet)
            kind = varint(body)
            channel, task = '-', '-'
            if state['play']:
                if kind == (0x18 if direction == 'down' else 0x09):
                    channel = body.read(varint(body)).decode()
                    if channel.lower() == 'questweft':
                        payload = body.read()
                        task = payload[-(35 if direction == 'down' else 12):][:4].hex()
            elif direction == 'down':
                if kind == 3:
                    state['compressed'] = True
                elif kind == 2:
                    state['play'] = True
            print(state['id'], (time.monotonic_ns()-start)//1000000, direction,
                  n+len(prefix), len(packet), kind, channel, task, flush=True)
            dst.sendall(prefix + data)


with socket.create_server(('127.0.0.1', 25585)) as relay:
    relay.settimeout(200)
    start = time.monotonic_ns()
    def handle(client_sock, index):
        with client_sock as client, socket.create_connection(('127.0.0.1', 25586)) as server:
            state = dict(id=index, play=False, compressed=False)
            for sock in client, server:
                sock.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
            upstream = threading.Thread(target=pump, args=(client, server, 'up', state))
            upstream.start()
            pump(server, client, 'down', state)
            upstream.join()

    connections = []
    for index in (1, 2):
        thread = threading.Thread(target=handle, args=(relay.accept()[0], index))
        thread.start()
        connections.append(thread)
    for thread in connections:
        thread.join()
