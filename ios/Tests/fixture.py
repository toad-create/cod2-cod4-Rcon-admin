import socket
import sys
import time
from pathlib import Path

with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as server:
    server.settimeout(12)
    server.bind(("127.0.0.1", 0))
    Path(sys.argv[1]).write_text(str(server.getsockname()[1]), encoding="ascii")
    packet, client = server.recvfrom(4096)
    assert packet == b"\xff\xff\xff\xffrcon fixture status", packet
    server.sendto(b"\xff\xff\xff\xffprint\nmap: mp_toujane\nnum score ping guid name lastmsg address qport rate\n", client)
    time.sleep(0.10)
    server.sendto(b"\xff\xff\xff\xffprint\n4 -2 35 12345 ^2First Player 0 127.0.0.1:28961 123 25000\n"
                  b"7 0 CNCT 0 Joining Player 0 127.0.0.1:28962 125 25000\n", client)
