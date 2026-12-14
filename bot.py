#!/usr/bin/env python3
"""
Fox VPN bot — принимает конфигурации (vless/ss/vmess/trojan/hysteria2/tuic)
и превращает их в управляемую подписку-ССЫЛКУ для HAPP, V2RayTun, v2rayNG.

Без внешнего сервера: бот поднимает встроенный HTTP-сервер на этом же
устройстве и выдаёт ссылку вида  http://127.0.0.1:8420/s/<ключ>
Клиент (HAPP и т.п.) на том же телефоне открывает её как обычную подписку
и умеет автообновление: содержимое по ссылке меняется, ссылка постоянна.

Запуск на Termux:
    pkg install python -y
    termux-wake-lock
    python3 bot.py            # или main.py

Команды администратора:
    /addconfig <имя>  — следующим сообщением прислать конфиги, пак станет активным
    /packs            — список паков
    /use <имя>        — сделать пак активным
    /del <имя>        — удалить пак
    /push             — разослать всем пользователям обновлённую подписку
    /users            — список пользователей
    /send <id|@user> <текст> — написать пользователю
    /id               — свой chat ID

Команды пользователя:
    /start, /sub      — получить ссылку на свою подписку
    /mylink           — ссылка на подписку
    прислать ссылки   — свои конфиги текстом -> персональная подписка
"""

import base64
import http.client
import http.server
import json
import os
import re
import socketserver
import subprocess
import sys
import threading
import time
import urllib.parse
import uuid

BOT_TOKEN = os.environ.get("BOT_TOKEN", "").strip()
ADMIN_ID = int(os.environ.get("ADMIN_ID", "0"))
HTTP_PORT = int(os.environ.get("SUB_PORT", "8420"))
PUBLIC_HOST = os.environ.get("SUB_HOST", "127.0.0.1")
DATA_FILE = os.environ.get(
    "BOT_DATA", os.path.join(os.path.dirname(os.path.abspath(__file__)), "bot_data.json")
)
API = "api.telegram.org"

if not BOT_TOKEN or not ADMIN_ID:
    print("Задайте переменные окружения BOT_TOKEN и ADMIN_ID, например:")
    print("  BOT_TOKEN=123:abc ADMIN_ID=7631565475 python3 bot.py")
    sys.exit(1)


# ---------------------------------------------------------------- data store

DEFAULT_DATA = {
    "packs": {},          # name -> {"links": [...], "added": epoch}
    "active": "",         # активный пак
    "users": {},          # str(chat_id) -> {..., "custom_links": [...], "key": "..."}
    "offset": 0,
}


def load_data():
    if os.path.exists(DATA_FILE):
        try:
            with open(DATA_FILE, "r", encoding="utf-8") as fh:
                saved = json.load(fh)
        except Exception as exc:
            print("Не удалось прочитать", DATA_FILE, ":", exc)
            saved = {}
    else:
        saved = {}
    data = json.loads(json.dumps(DEFAULT_DATA))
    data.update({k: v for k, v in saved.items() if k in DEFAULT_DATA})
    return data


DATA = load_data()
DATA_LOCK = threading.Lock()


def save_data():
    with DATA_LOCK:
        tmp = DATA_FILE + ".tmp"
        with open(tmp, "w", encoding="utf-8") as fh:
            json.dump(DATA, fh, ensure_ascii=False, indent=1)
        os.replace(tmp, DATA_FILE)


# ------------------------------------------------- встроенный конвертер

SUPPORTED_SCHEMES = (
    "vless://", "vmess://", "trojan://", "ss://",
    "hysteria2://", "hy2://", "hysteria://", "tuic://",
    "socks://", "socks5://", "http://", "https://",
)


def extract_links(text):
    """Ссылки поддерживаемых протоколов из произвольного текста, без дубликатов."""
    if not text:
        return []
    links, seen = [], set()
    for candidate in re.split(r"[\s;]+", text):
        candidate = candidate.strip().strip(",").strip('"').strip("'").strip()
        if not candidate or "://" not in candidate:
            continue
        scheme = candidate.split("://", 1)[0].lower() + "://"
        if scheme not in SUPPORTED_SCHEMES or candidate in seen:
            continue
        seen.add(candidate)
        links.append(candidate)
    return links


def to_plain(links):
    return "\n".join(links)


def to_base64(links):
    return base64.b64encode(to_plain(links).encode("utf-8")).decode("ascii")


def summarize(links):
    counts = {}
    for link in links:
        scheme = link.split("://", 1)[0].lower()
        counts[scheme] = counts.get(scheme, 0) + 1
    parts = ["%s: %d" % (scheme, count) for scheme, count in sorted(counts.items())]
    names = [urllib.parse.unquote(urllib.parse.urlparse(link).fragment)[:60] for link in links]
    names = [name for name in names if name]
    summary = "Конфигураций: %d (%s)" % (len(links), ", ".join(parts))
    if names:
        summary += "\nСерверы: " + ", ".join(names[:5]) + ("…" if len(names) > 5 else "")
    return summary


def links_for_key(key):
    """Ссылки подписки по ключу: свои конфиги пользователя или активный пак."""
    with DATA_LOCK:
        for record in DATA["users"].values():
            if record.get("key") == key:
                custom = record.get("custom_links") or []
                if custom:
                    return custom
                pack = DATA["packs"].get(DATA["active"])
                if pack and pack["links"]:
                    return pack["links"]
                return []
    return []


# ------------------------------------------- встроенный HTTP-сервер подписок

class SubHandler(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, fmt, *args):
        pass

    def _respond(self, code, body, content_type="text/plain; charset=utf-8"):
        self.send_response(code)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Subscription-Userinfo", "upload=0; download=0; total=0; expire=0")
        self.send_header("Profile-Update-Interval", "6")
        self.send_header("Connection", "close")
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        path = urllib.parse.urlparse(self.path).path
        match = re.fullmatch(r"/s/([A-Za-z0-9_-]{6,64})", path)
        if not match:
            self._respond(404, b"not found")
            return
        links = links_for_key(match.group(1))
        if not links:
            self._respond(404, b"subscription is empty")
            return
        self._respond(200, to_base64(links).encode("ascii"))


class SubServer(socketserver.ThreadingMixIn, http.server.HTTPServer):
    daemon_threads = True
    allow_reuse_address = True


def start_sub_server(port):
    for candidate in range(port, port + 20):
        try:
            server = SubServer(("0.0.0.0", candidate), SubHandler)
        except OSError:
            continue
        thread = threading.Thread(target=server.serve_forever, daemon=True)
        thread.start()
        return candidate
    return None


def subscription_url(key, port):
    return "http://%s:%d/s/%s" % (PUBLIC_HOST, port, key)


# ------------------------------------------- Telegram API (keep-alive, быстро)


class TelegramApi:
    """Постоянное HTTPS-соединение к Bot API: без нового TLS-хендшейка на
    каждый запрос — на мобильном интернете это экономит 0.3-1 с на вызов."""

    def __init__(self, token):
        self.token = token
        self.conn = None

    def _connection(self):
        if self.conn is None:
            self.conn = http.client.HTTPSConnection(API, timeout=45)
        return self.conn

    def _drop(self):
        if self.conn is not None:
            try:
                self.conn.close()
            except Exception:
                pass
            self.conn = None

    def call(self, method, timeout=40, retries=2, **params):
        body = json.dumps(params).encode("utf-8")
        headers = {
            "Content-Type": "application/json; charset=utf-8",
            "Connection": "keep-alive",
        }
        last_error = None
        for attempt in range(retries):
            try:
                conn = self._connection()
                conn.timeout = timeout
                conn.request("POST", "/bot%s/%s" % (self.token, method), body=body, headers=headers)
                response = conn.getresponse()
                answer = json.loads(response.read().decode("utf-8"))
                if not answer.get("ok"):
                    raise RuntimeError(answer.get("description", "unknown error"))
                return answer.get("result")
            except (http.client.HTTPException, OSError, ValueError, RuntimeError) as exc:
                last_error = exc
                self._drop()
                if "409 Conflict" in str(exc):
                    raise
        raise last_error

    def send_message(self, chat_id, text):
        try:
            self.call("sendMessage", chat_id=chat_id, text=text[:4000])
        except Exception as exc:
            print("sendMessage ->", chat_id, "ошибка:", exc)


API_CLIENT = TelegramApi(BOT_TOKEN)


def send(chat_id, text):
    API_CLIENT.send_message(chat_id, text)


def is_admin(message):
    return message.get("from", {}).get("id") == ADMIN_ID


# ----------------------------------------------------------------- подписки

SUBSCRIPTION_INSTRUCTIONS = (
    "📱 Как добавить подписку по ссылке:\n"
    "• HAPP: Подписки → «+» → вставить ссылку → сохранить.\n"
    "• V2RayTun: Подписки → «+» → вставить ссылку.\n"
    "• v2rayNG: Подписки → «+» → вставить ссылку.\n"
    "Ссылка постоянная: содержимое обновляется автоматически, /push доставит "
    "уведомление об обновлении.\n"
    "⚠️ Ссылка работает, пока запущен бот на этом устройстве."
)


def ensure_key(record):
    if not record.get("key"):
        record["key"] = uuid.uuid4().hex[:16]
    return record["key"]


def register_user(message):
    user = message["from"]
    chat_id = str(message["chat"]["id"])
    with DATA_LOCK:
        record = DATA["users"].setdefault(chat_id, {})
        record.update(
            {
                "id": user.get("id"),
                "username": user.get("username", ""),
                "name": " ".join(x for x in [user.get("first_name"), user.get("last_name")] if x)
                or user_label(user),
                "since": record.get("since", int(time.time())),
                "last_seen": int(time.time()),
            }
        )
        key = ensure_key(record)
    return record, key


def user_label(user):
    username = user.get("username")
    name = " ".join(x for x in [user.get("first_name"), user.get("last_name")] if x)
    return "@" + username if username else (name or str(user.get("id")))


def deliver_subscription(chat_id, record, key, note=""):
    if record.get("custom_links"):
        source = "ваши конфигурации"
    elif DATA["packs"].get(DATA["active"], {}).get("links"):
        source = "пак «%s»" % DATA["active"]
    else:
        send(chat_id, "Конфигурации ещё не загружены. Ожидайте — администратор скоро их добавит.")
        return False
    url = subscription_url(key, SUB_PORT)
    send(
        chat_id,
        "🔗 Ваша подписка%s:\n%s\n\n%s" % (note, url, SUBSCRIPTION_INSTRUCTIONS),
    )
    return True


# --------------------------------------------------------------- bot commands

PENDING_ADD = None


def handle_user(message, text):
    chat_id = message["chat"]["id"]
    record, key = register_user(message)
    if text in ("/start", "/sub", "/help", "/mylink"):
        if deliver_subscription(chat_id, record, key):
            save_data()
        return
    links = extract_links(text)
    if links:
        with DATA_LOCK:
            record["custom_links"] = links
        save_data()
        send(chat_id, "🔁 Принято: %s\nСсылка на подписку обновлена — она та же, просто откройте "
                      "обновление в клиенте." % summarize(links))
        deliver_subscription(chat_id, record, key)
        if not is_admin(message):
            send(ADMIN_ID, "🆕 %s (id %s) обновил свои конфигурации: %d шт."
                           % (user_label(message["from"]), chat_id, len(links)))
        return
    send(chat_id, "Отправьте /start, чтобы получить ссылку на подписку, или пришлите свои конфиги "
                  "текстом (vless://, ss://, vmess://, trojan://…)")


def handle_admin(message, text):
    global PENDING_ADD
    chat_id = message["chat"]["id"]
    record, key = register_user(message)

    if PENDING_ADD is not None:
        links = extract_links(text)
        if links:
            with DATA_LOCK:
                DATA["packs"][PENDING_ADD] = {"links": links, "added": int(time.time())}
                DATA["active"] = PENDING_ADD
            save_data()
            send(chat_id, "✅ Пак «%s» сохранён: конфигураций %d, он теперь активный.\n"
                          "Чтобы разослать обновлённую подписку всем: /push" % (PENDING_ADD, len(links)))
        else:
            send(chat_id, "Не нашёл ни одной ссылки. Пришлите текст с vless://, ss:// и т.п. или /cancel.")
        PENDING_ADD = None
        return

    if text.startswith("/addconfig"):
        parts = text.split(maxsplit=1)
        if len(parts) < 2:
            send(chat_id, "Использование: /addconfig <имя пака>")
            return
        PENDING_ADD = parts[1].strip()
        send(chat_id, "Пришлите следующим сообщением конфигурации для пака «%s» "
                      "(по одной в строке или через «;»). /cancel — отмена." % PENDING_ADD)
    elif text.startswith("/cancel"):
        PENDING_ADD = None
        send(chat_id, "Отменено.")
    elif text.startswith("/packs"):
        if not DATA["packs"]:
            send(chat_id, "Паков нет. Создайте: /addconfig <имя>")
            return
        lines = []
        for name, pack in DATA["packs"].items():
            marker = " ✅ активный" if name == DATA["active"] else ""
            lines.append("• %s — конфигураций %d%s" % (name, len(pack["links"]), marker))
        send(chat_id, "\n".join(lines))
    elif text.startswith("/use"):
        parts = text.split(maxsplit=1)
        name = parts[1].strip() if len(parts) > 1 else ""
        if name in DATA["packs"]:
            with DATA_LOCK:
                DATA["active"] = name
            save_data()
            send(chat_id, "Активный пак: «%s». Разослать обновления всем: /push" % name)
        else:
            send(chat_id, "Такого пака нет. /packs — список.")
    elif text.startswith("/del"):
        parts = text.split(maxsplit=1)
        name = parts[1].strip() if len(parts) > 1 else ""
        if name in DATA["packs"]:
            with DATA_LOCK:
                del DATA["packs"][name]
                if DATA["active"] == name:
                    DATA["active"] = ""
            save_data()
            send(chat_id, "Пак «%s» удалён." % name)
        else:
            send(chat_id, "Такого пака нет.")
    elif text.startswith("/push"):
        sent = 0
        with DATA_LOCK:
            snapshot = {cid: dict(rec) for cid, rec in DATA["users"].items()}
        for chat_id_str, rec in snapshot.items():
            if deliver_subscription(int(chat_id_str), rec, rec.get("key", ""), note=" · обновление"):
                sent += 1
                time.sleep(0.3)
        send(chat_id, "Ссылки на обновлённую подписку отправлены: %d пользователей." % sent)
    elif text.startswith("/users"):
        if not DATA["users"]:
            send(chat_id, "Пользователей пока нет.")
            return
        lines = []
        for rec in DATA["users"].values():
            when = time.strftime("%d.%m.%Y %H:%M", time.localtime(rec.get("last_seen", 0)))
            extra = " · свои конфиги" if rec.get("custom_links") else ""
            lines.append("• %s (id %s) — активность: %s%s" % (rec.get("name"), rec.get("id"), when, extra))
        send(chat_id, "\n".join(lines))
    elif text.startswith("/send"):
        parts = text.split(maxsplit=2)
        if len(parts) < 3:
            send(chat_id, "Использование: /send <id|@username> <текст>")
            return
        target, body = parts[1].strip().lstrip("@"), parts[2]
        chat = None
        for rec in DATA["users"].values():
            if str(rec.get("id")) == target or rec.get("username") == target:
                chat = rec.get("id")
                break
        if chat is None:
            send(chat_id, "Пользователь не найден. /users — список.")
        else:
            send(chat, body)
            send(chat_id, "Отправлено.")
    elif text.startswith("/id"):
        send(chat_id, "Ваш chat ID: %s" % chat_id)
    else:
        send(chat_id, "Команды админа: /addconfig, /packs, /use, /del, /push, /users, /send, /id")


def handle_update(update):
    message = update.get("message")
    if not message or not message.get("text"):
        return
    text = message["text"].strip()
    if is_admin(message):
        handle_admin(message, text)
    else:
        handle_user(message, text)


SUB_PORT = 0


def main():
    global SUB_PORT
    try:
        subprocess.run(["termux-wake-lock"], capture_output=True, timeout=5)
    except Exception:
        pass
    SUB_PORT = start_sub_server(HTTP_PORT)
    if SUB_PORT is None:
        print("Не удалось занять порт %d…%d" % (HTTP_PORT, HTTP_PORT + 19))
        sys.exit(1)
    print("HTTP-сервер подписок: http://%s:%d/ (порт можно поменять: SUB_PORT=…)" % (PUBLIC_HOST, SUB_PORT))
    me = API_CLIENT.call("getMe", timeout=15)
    print("Бот @%s запущен. Администратор: %s. Данные: %s" % (me["username"], ADMIN_ID, DATA_FILE))
    with DATA_LOCK:
        for record in DATA["users"].values():
            ensure_key(record)
        offset = DATA.get("offset", 0)
    save_data()
    while True:
        try:
            updates = API_CLIENT.call("getUpdates", timeout=35, offset=offset + 1, allowed_updates=["message"])
        except Exception as exc:
            print("getUpdates ошибка:", exc)
            time.sleep(3)
            continue
        for update in updates:
            offset = max(offset, update.get("update_id", offset))
            with DATA_LOCK:
                DATA["offset"] = offset
            try:
                handle_update(update)
            except Exception as exc:
                print("Ошибка обработки update:", exc)
        if updates:
            save_data()


if __name__ == "__main__":
    main()
