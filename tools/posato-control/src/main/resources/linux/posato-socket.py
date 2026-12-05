"""Connects to the Linux pausing service's socket as the session user, for posato-control's `linux check socket`.

posato-control pipes this script to `python3 - <path> [<line>]` in the guest. It connects to the Unix socket at PATH,
sends LINE and a newline when given, reads one answer line, and prints one JSON object: the socket, whether it
connected, and the reply or the error. A refused connection is a result, not a failure.
"""
import json
import socket
import sys

TIMEOUT_SECONDS = 10


def main():
    path = sys.argv[1]
    line = sys.argv[2] if len(sys.argv) > 2 else None
    result = {"socket": path, "connected": False}
    client = socket.socket(socket.AF_UNIX, socket.SOCK_STREAM)
    client.settimeout(TIMEOUT_SECONDS)
    try:
        client.connect(path)
        result["connected"] = True
        if line is not None:
            client.sendall(line.encode("utf-8") + b"\n")
            answer = b""
            while b"\n" not in answer:
                chunk = client.recv(4096)
                if not chunk:
                    break
                answer += chunk
            result["reply"] = answer.split(b"\n", 1)[0].decode("utf-8", "replace")
    except OSError as error:
        result["error"] = f"{type(error).__name__}: {error}"
    finally:
        client.close()
    print(json.dumps(result))


main()
