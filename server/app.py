#!/usr/bin/env python3
"""Fox VPN registration & subscription server.

Single-file, standard-library only (no pip dependencies). Stores data in a
JSON file. Run:

    FOX_ADMIN_TOKEN=secret FOX_PORT=8080 python3 server/app.py

API:
    POST /api/register            {"tg_username": "..."}            -> pending registration
    GET  /api/registrations       header X-Admin-Token              -> all registrations
    POST /api/issue               header X-Admin-Token              -> issue key + subscription
    GET  /api/subscriptions       header X-Admin-Token              -> all subscriptions
    GET  /sub/{key}                                                 -> payload text (vless://...; vless://...)
    GET  /api/health                                                -> {"status": "ok"}
"""

import json
import os
import re
import secrets
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import urlparse

DATA_FILE = Path(os.environ.get("FOX_DATA_FILE", "fox_data.json"))
ADMIN_TOKEN = os.environ.get("FOX_ADMIN_TOKEN", "change-me")
PORT = int(os.environ.get("FOX_PORT", "8080"))

TG_USERNAME_RE = re.compile(r"^[A-Za-z0-9_]{4,32}$")
KEY_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

MAX_PAYLOAD_BYTES = 64 * 1024
MAX_REGISTRATIONS = 5000
MAX_SUBSCRIPTIONS = 5000


def generate_key(length: int = 10) -> str:
    return "".join(secrets.choice(KEY_ALPHABET) for _ in range(length))


def validate_username(username: str) -> bool:
    return bool(TG_USERNAME_RE.fullmatch(username or ""))


class Store:
    def __init__(self, path: Path):
        self.path = path
        self.lock = threading.Lock()
        self.data = {"registrations": [], "subscriptions": []}
        self._load()

    def _load(self) -> None:
        if self.path.exists():
            try:
                self.data = json.loads(self.path.read_text(encoding="utf-8"))
            except (json.JSONDecodeError, OSError):
                self.data = {"registrations": [], "subscriptions": []}
        self.data.setdefault("registrations", [])
        self.data.setdefault("subscriptions", [])

    def save(self) -> None:
        tmp = self.path.with_suffix(".tmp")
        tmp.write_text(json.dumps(self.data, ensure_ascii=False, indent=2), encoding="utf-8")
        tmp.replace(self.path)

    # -- registrations ----------------------------------------------------

    def create_registration(self, tg_username: str, device: str) -> dict:
        with self.lock:
            now = int(time.time())
            for reg in self.data["registrations"]:
                if reg["tg_username"].lower() == tg_username.lower() and reg["status"] == "pending":
                    reg["created_at"] = now
                    reg["device"] = device
                    self.save()
                    return reg
            reg = {
                "id": secrets.token_hex(8),
                "tg_username": tg_username,
                "device": device,
                "status": "pending",
                "created_at": now,
                "key": None,
            }
            self.data["registrations"].append(reg)
            self.data["registrations"] = self.data["registrations"][-MAX_REGISTRATIONS:]
            self.save()
            return reg

    def list_registrations(self) -> list:
        with self.lock:
            return list(reversed(self.data["registrations"]))

    def issue(self, registration_id: str, payload: str, expires_at: int, note: str) -> dict | None:
        with self.lock:
            reg = next(
                (r for r in self.data["registrations"] if r["id"] == registration_id),
                None,
            )
            if reg is None:
                return None
            key = generate_key()
            while any(s["key"] == key for s in self.data["subscriptions"]):
                key = generate_key()
            sub = {
                "key": key,
                "tg_username": reg["tg_username"],
                "payload": payload,
                "expires_at": expires_at,
                "note": note,
                "created_at": int(time.time()),
            }
            self.data["subscriptions"].append(sub)
            self.data["subscriptions"] = self.data["subscriptions"][-MAX_SUBSCRIPTIONS:]
            reg["status"] = "issued"
            reg["key"] = key
            self.save()
            return sub

    # -- subscriptions ----------------------------------------------------

    def list_subscriptions(self) -> list:
        with self.lock:
            return list(self.data["subscriptions"])

    def find_subscription(self, key: str) -> dict | None:
        with self.lock:
            for sub in self.data["subscriptions"]:
                if sub["key"] == key:
                    return dict(sub)
            return None


STORE = Store(DATA_FILE)


class FoxHandler(BaseHTTPRequestHandler):
    server_version = "FoxSubsServer/1.1"

    def log_message(self, fmt, *args):  # quieter logs
        print("%s - %s" % (self.address_string(), fmt % args))

    def _send(self, code: int, body: bytes, content_type: str) -> None:
        self.send_response(code)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Access-Control-Allow-Origin", "*")
        self.end_headers()
        self.wfile.write(body)

    def _json(self, code: int, obj) -> None:
        self._send(code, json.dumps(obj, ensure_ascii=False).encode("utf-8"), "application/json; charset=utf-8")

    def _read_json(self) -> dict:
        length = int(self.headers.get("Content-Length") or 0)
        if length <= 0 or length > MAX_PAYLOAD_BYTES:
            return {}
        try:
            return json.loads(self.rfile.read(length).decode("utf-8"))
        except (json.JSONDecodeError, UnicodeDecodeError):
            return {}

    def _authorized(self) -> bool:
        token = self.headers.get("X-Admin-Token", "")
        return bool(token) and secrets.compare_digest(token, ADMIN_TOKEN)

    def do_GET(self):
        path = urlparse(self.path).path
        if path == "/api/health":
            self._json(200, {"status": "ok"})
        elif path.startswith("/sub/"):
            key = path[len("/sub/"):].strip("/").upper()
            sub = STORE.find_subscription(key)
            if sub is None:
                self._json(404, {"error": "subscription not found"})
            else:
                self._send(200, sub["payload"].encode("utf-8"), "text/plain; charset=utf-8")
        elif path == "/api/registrations":
            if not self._authorized():
                self._json(401, {"error": "unauthorized"})
            else:
                self._json(200, {"registrations": STORE.list_registrations()})
        elif path == "/api/subscriptions":
            if not self._authorized():
                self._json(401, {"error": "unauthorized"})
            else:
                self._json(200, {"subscriptions": STORE.list_subscriptions()})
        else:
            self._json(404, {"error": "not found"})

    def do_POST(self):
        path = urlparse(self.path).path
        body = self._read_json()
        if path == "/api/register":
            username = str(body.get("tg_username", "")).lstrip("@").strip()
            if not validate_username(username):
                self._json(400, {"error": "invalid tg_username"})
                return
            device = str(body.get("device", ""))[:120]
            reg = STORE.create_registration(username, device)
            self._json(200, {"id": reg["id"], "status": reg["status"], "tg_username": reg["tg_username"]})
        elif path == "/api/issue":
            if not self._authorized():
                self._json(401, {"error": "unauthorized"})
                return
            registration_id = str(body.get("registration_id", ""))
            payload = str(body.get("payload", ""))
            if not payload.strip():
                self._json(400, {"error": "payload is empty"})
                return
            if len(payload.encode("utf-8")) > MAX_PAYLOAD_BYTES:
                self._json(400, {"error": "payload too large"})
                return
            expires_at = int(body.get("expires_at") or 0)
            if expires_at <= int(time.time()):
                self._json(400, {"error": "expires_at must be in the future"})
                return
            sub = STORE.issue(registration_id, payload.strip(), expires_at, str(body.get("note", ""))[:200])
            if sub is None:
                self._json(404, {"error": "registration not found"})
            else:
                self._json(200, {"key": sub["key"], "tg_username": sub["tg_username"], "expires_at": sub["expires_at"]})
        else:
            self._json(404, {"error": "not found"})


def main() -> None:
    server = ThreadingHTTPServer(("0.0.0.0", PORT), FoxHandler)
    print(f"FoxSubs server on :{PORT}, admin token is set: {ADMIN_TOKEN != 'change-me'}")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        server.shutdown()


if __name__ == "__main__":
    main()
