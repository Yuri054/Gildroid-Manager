#!/usr/bin/env python3
"""A small session server for Floe Monochrome's "API key" access.

Monochrome's usage policy says an API key must not be put in an app. Keep it on a machine
of your own instead: this server exchanges it at Monochrome's POST /session and hands Floe
only the session it gets back ({"session": "...", "expires": <unix seconds>}).

Settings, from the environment:
  MONOCHROME_API_KEY   your key (mk.…). Required. Never commit it or share it.
  FLOE_PASSWORD        the password Floe sends as "Authorization: Bearer …". Strongly advised.
  BIND                 address to listen on (default 127.0.0.1)
  PORT                 port to listen on (default 8787)

Floe asks with POST on / or /session. One session is kept and handed out until half an hour
before it runs out, so Monochrome is asked for one about every 11 hours. A 429 from Monochrome
is passed on with its Retry-After and waited out, never retried sooner.

Python 3.8 or later, standard library only. Put it behind HTTPS (a reverse proxy such as
Caddy or nginx, or a tunnel) before reaching it from outside your home network.
"""

import hmac
import json
import os
import sys
import threading
import time
import urllib.error
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

CONDUCTOR = "https://conductor.monochrome.st"
REFRESH_MARGIN = 30 * 60

KEY = os.environ.get("MONOCHROME_API_KEY", "").strip()
PASSWORD = os.environ.get("FLOE_PASSWORD", "")
BIND = os.environ.get("BIND", "127.0.0.1")
PORT = int(os.environ.get("PORT", "8787"))

_lock = threading.Lock()
_session = None  # (session, expires)
_blocked_until = 0.0  # after a 429, when Monochrome may be asked again


class Refused(Exception):
    def __init__(self, status, body, retry_after=None):
        super().__init__(body)
        self.status = status
        self.body = body
        self.retry_after = retry_after


def _exchange():
    """Asks Monochrome for a new session with the key."""
    req = urllib.request.Request(
        CONDUCTOR + "/session",
        data=json.dumps({"key": KEY}).encode(),
        headers={"Content-Type": "application/json", "Accept": "application/json",
                 "User-Agent": "floe-monochrome-session-server"},
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=20) as r:
            o = json.load(r)
    except urllib.error.HTTPError as e:
        raw = e.read().decode("utf-8", "replace")
        try:
            error = json.loads(raw).get("error") or raw
        except ValueError:
            error = raw or str(e.code)
        raise Refused(e.code, {"error": error}, e.headers.get("Retry-After"))
    except (urllib.error.URLError, OSError) as e:
        raise Refused(502, {"error": "UPSTREAM_UNREACHABLE", "detail": str(e)})
    session = o.get("session")
    if not session:
        raise Refused(502, {"error": "NO_SESSION"})
    expires = int(o.get("expires") or 0) or int(time.time()) + 3600
    return session, expires


def current_session():
    global _session, _blocked_until
    with _lock:
        now = time.time()
        if _session and _session[1] - REFRESH_MARGIN > now:
            return _session
        if now < _blocked_until:
            raise Refused(429, {"error": "RATE_LIMITED"}, str(int(_blocked_until - now) + 1))
        try:
            _session = _exchange()
        except Refused as e:
            if e.status == 429:
                wait = int(e.retry_after) if (e.retry_after or "").isdigit() else 60
                _blocked_until = now + wait
            raise
        return _session


class Handler(BaseHTTPRequestHandler):
    server_version = "floe-monochrome-session"

    def _send(self, status, body, headers=None):
        data = json.dumps(body).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Length", str(len(data)))
        for k, v in (headers or {}).items():
            self.send_header(k, v)
        self.end_headers()
        self.wfile.write(data)

    def do_POST(self):
        if self.path.split("?")[0].rstrip("/") not in ("", "/session"):
            return self._send(404, {"error": "NOT_FOUND"})
        length = int(self.headers.get("Content-Length") or 0)
        if length:
            self.rfile.read(min(length, 4096))
        if PASSWORD:
            given = self.headers.get("Authorization", "")
            if not hmac.compare_digest(given.encode(), ("Bearer " + PASSWORD).encode()):
                return self._send(401, {"error": "UNAUTHORIZED"})
        try:
            session, expires = current_session()
        except Refused as e:
            extra = {"Retry-After": e.retry_after} if e.retry_after else None
            return self._send(e.status, e.body, extra)
        self._send(200, {"session": session, "expires": expires})

    def do_GET(self):
        self._send(405, {"error": "USE_POST"})

    def log_message(self, fmt, *args):
        # Requests only: never the key or a session.
        sys.stderr.write("%s %s\n" % (self.address_string(), fmt % args))


def main():
    if not KEY:
        sys.exit("Set MONOCHROME_API_KEY to your Monochrome API key.")
    if not PASSWORD:
        print("Warning: FLOE_PASSWORD isn't set, so anyone who can reach this server gets sessions.",
              file=sys.stderr)
    print("Floe Monochrome session server on http://%s:%d/session" % (BIND, PORT), file=sys.stderr)
    ThreadingHTTPServer((BIND, PORT), Handler).serve_forever()


if __name__ == "__main__":
    main()
