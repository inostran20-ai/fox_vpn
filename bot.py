#!/usr/bin/env python3
"""
Fox VPN bot (Termux edition) — принимает конфигурации пользователя и
превращает их в управляемую подписку для HAPP, V2RayTun, v2rayNG и других
клиентов. Администратор управляет паками конфигураций и рассылает
обновлённые подписки всем пользователям одной командой.

Запуск на Termux:

    pkg install python termux-api
    termux-wake-lock
    BOT_TOKEN="123456:ABC..." ADMIN_ID=123456789 python3 bot.py

Скорость: держится одно постоянное HTTPS-соединение с Telegram (keep-alive),
поэтому каждый ответ быстрее на 0.3-1 с по сравнению с новым соединением
на каждый запрос. termux-wake-lock не даёт Android усыпить бота.

Команды администратора:
    /addconfig <имя>  — следующим сообщением прислать конфиги, пак станет активным
    /packs            — список паков
    /use <имя>        — сделать пак активным
    /del <имя>        — удалить пак
    /push             — разослать всем пользователям обновлённую подписку
    /users            — список пользователей
    /send <id|@user> <текст> — написать пользователю

Команды пользователя:
    /start, /sub      — получить свою подписку файлом
    прислать ссылки   — свои конфиги текстом -> персональная подписка
    /help             — помощь
"""

import base64
import http.client
import json
import os
import re
import subprocess
import sys
import time
import urllib.parse
import uuid


# ------------------------------------------------- встроенный конвертер
# Копия converter.py, чтобы бот был одним автономным файлом (удобно для Termux).

SUPPORTED_SCHEMES = (
    "vless://", "vmess://", "trojan://", "ss://",
    "hysteria2://", "hy2://", "hysteria://", "tuic://",
    "socks://", "http://", "https://",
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

BOT_TOKEN = os.environ.get("BOT_TOKEN", "").strip()
ADMIN_ID = int(os.environ.get("ADMIN_ID", "0"))
DATA_FILE = os.environ.get("BOT_DATA", os.path.join(os.path.dirname(os.path.abspath(__file__)), "bot_data.json"))
API = "api.telegram.org"

if not BOT_TOKEN or not ADMIN_ID:
    print("Задайте переменные окружения BOT_TOKEN и ADMIN_ID, например:")
    print('  BOT_TOKEN="123456:ABC-DEF" ADMIN_ID=123456789 python3 bot.py')
    sys.exit(1)


# ---------------------------------------------------------------- data store

DEFAULT_DATA = {
    "packs": {},        # name -> {"links": [...], "added": epoch}
    "active": "",       # активный пак
    "users": {},        # str(chat_id) -> {..., "custom_links": [...]}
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


def save_data():
    tmp = DATA_FILE + ".tmp"
    with open(tmp, "w", encoding="utf-8") as fh:
        json.dump(DATA, fh, ensure_ascii=False, indent=1)
    os.replace(tmp, DATA_FILE)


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

    def send_document(self, chat_id, filename, content, caption=""):
        """sendDocument с multipart/form-data поверх того же keep-alive соединения."""
        boundary = "----FoxSub" + uuid.uuid4().hex
        parts = [
            ("chat_id", str(chat_id), None),
            ("caption", caption[:1000], None),
        ]
        body = b""
        for name, value, _ in parts:
            body += (
                "--%s\r\nContent-Disposition: form-data; name=\"%s\"\r\n\r\n%s\r\n"
                % (boundary, name, value)
            ).encode("utf-8")
        body += (
            '--%s\r\nContent-Disposition: form-data; name="document"; filename="%s"\r\n'
            "Content-Type: text/plain\r\n\r\n" % (boundary, filename)
        ).encode("utf-8") + content + ("\r\n--%s--\r\n" % boundary).encode("utf-8")
        headers = {
            "Content-Type": "multipart/form-data; boundary=%s" % boundary,
            "Connection": "keep-alive",
        }
        for attempt in range(2):
            try:
                conn = self._connection()
                conn.timeout = 60
                conn.request("POST", "/bot%s/sendDocument" % self.token, body=body, headers=headers)
                response = conn.getresponse()
                answer = json.loads(response.read().decode("utf-8"))
                if not answer.get("ok"):
                    raise RuntimeError(answer.get("description", "unknown error"))
                return answer.get("result")
            except (http.client.HTTPException, OSError, ValueError, RuntimeError) as exc:
                self._drop()
                if attempt == 1:
                    print("sendDocument ->", chat_id, "ошибка:", exc)
        return None


API_CLIENT = TelegramApi(BOT_TOKEN)


def send(chat_id, text):
    API_CLIENT.send_message(chat_id, text)


def is_admin(message):
    return message.get("from", {}).get("id") == ADMIN_ID


# ----------------------------------------------------------------- подписки

SUBSCRIPTION_INSTRUCTIONS = (
    "📱 Как добавить подписку:\n"
    "• HAPP: Подписки → «+» → «Импорт из файла» → выберите файл (или скопируйте "
    "содержимое и вставьте).\n"
    "• V2RayTun: Подписки → «+» → «Вставить из буфера» (сначала откройте файл и "
    "скопируйте текст).\n"
    "• v2rayNG: Подписки → «+» → вставьте содержимое в поле или импортируйте файл.\n"
    "Файл — стандартная base64-подписка, обновления приходят от бота командой /push."
)


def subscription_for(record):
    """Ссылки пользователя: свои (custom_links) или активный пак админа."""
    custom = record.get("custom_links") or []
    if custom:
        return custom, "ваши конфигурации"
    pack = DATA["packs"].get(DATA["active"])
    if pack and pack["links"]:
        return pack["links"], "пак «%s»" % DATA["active"]
    return None, ""


def deliver_subscription(chat_id, record, note=""):
    links, source = subscription_for(record)
    if not links:
        send(chat_id, "Конфигурации ещё не загружены. Ожидайте — администратор скоро их добавит.")
        return False
    summary = summarize(links)
    caption = "📦 Подписка Fox VPN (%s)%s\n\n%s\n\n%s" % (source, note, summary, SUBSCRIPTION_INSTRUCTIONS)
    API_CLIENT.send_document(chat_id, "fox_subscription.txt", to_base64(links).encode("utf-8"), caption)
    return True


def register_user(message):
    user = message["from"]
    chat_id = str(message["chat"]["id"])
    record = DATA["users"].setdefault(chat_id, {})
    record.update(
        {
            "id": user.get("id"),
            "username": user.get("username", ""),
            "name": user.get("first_name", "") or user_label(user),
            "since": record.get("since", int(time.time())),
            "last_seen": int(time.time()),
        }
    )
    return record


def user_label(user):
    username = user.get("username")
    name = " ".join(x for x in [user.get("first_name"), user.get("last_name")] if x)
    return "@" + username if username else (name or str(user.get("id")))


# --------------------------------------------------------------- bot commands

PENDING_ADD = None  # имя пака, который ждём следующим текстом от админа


def handle_user(message, text):
    chat_id = message["chat"]["id"]
    record = register_user(message)
    if text in ("/start", "/sub", "/help"):
        if deliver_subscription(chat_id, record):
            save_data()
        return
    links = extract_links(text)
    if links:
        record["custom_links"] = links
        save_data()
        send(chat_id, "🔁 Принято: %s\nОтправляю обновлённую подписку файлом." % summarize(links))
        deliver_subscription(chat_id, record)
        if not is_admin(message):
            send(ADMIN_ID, "🆕 %s (id %s) обновил свои конфигурации: %d шт." % (user_label(message["from"]), chat_id, len(links)))
        return
    send(chat_id, "Отправьте /start, чтобы получить подписку, или пришлите свои конфиги текстом "
                  "(vless://, ss://, vmess://, trojan://…)")


def handle_admin(message, text):
    global PENDING_ADD
    chat_id = message["chat"]["id"]
    register_user(message)

    if PENDING_ADD is not None:
        import re

        links = [ln.strip() for ln in re.split(r"[\r\n;]+", text) if "://" in ln]
        if links:
            links = extract_links("\n".join(links))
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
        name = text.split(maxsplit=1)[1].strip() if len(text.split(maxsplit=1)) > 1 else ""
        if name in DATA["packs"]:
            DATA["active"] = name
            save_data()
            send(chat_id, "Активный пак: «%s». Разослать обновления всем: /push" % name)
        else:
            send(chat_id, "Такого пака нет. /packs — список.")
    elif text.startswith("/del"):
        name = text.split(maxsplit=1)[1].strip() if len(text.split(maxsplit=1)) > 1 else ""
        if name in DATA["packs"]:
            del DATA["packs"][name]
            if DATA["active"] == name:
                DATA["active"] = ""
            save_data()
            send(chat_id, "Пак «%s» удалён." % name)
        else:
            send(chat_id, "Такого пака нет.")
    elif text.startswith("/push"):
        sent = 0
        for chat_id_str, record in list(DATA["users"].items()):
            try:
                if deliver_subscription(int(chat_id_str), record, note=" · обновление"):
                    sent += 1
                    time.sleep(0.5)
            except Exception as exc:
                print("push ->", chat_id_str, "ошибка:", exc)
        send(chat_id, "Обновлённая подписка отправлена: %d пользователей." % sent)
    elif text.startswith("/users"):
        if not DATA["users"]:
            send(chat_id, "Пользователей пока нет.")
            return
        lines = []
        for record in DATA["users"].values():
            when = time.strftime("%d.%m.%Y %H:%M", time.localtime(record.get("last_seen", 0)))
            extra = " · свои конфиги" if record.get("custom_links") else ""
            lines.append("• %s (id %s) — активность: %s%s" % (record.get("name"), record.get("id"), when, extra))
        send(chat_id, "\n".join(lines))
    elif text.startswith("/send"):
        parts = text.split(maxsplit=2)
        if len(parts) < 3:
            send(chat_id, "Использование: /send <id|@username> <текст>")
            return
        target, body = parts[1].strip().lstrip("@"), parts[2]
        chat = None
        for record in DATA["users"].values():
            if str(record.get("id")) == target or record.get("username") == target:
                chat = record.get("id")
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


def main():
    try:
        subprocess.run(["termux-wake-lock"], capture_output=True, timeout=5)
    except Exception:
        pass
    me = API_CLIENT.call("getMe", timeout=15)
    print("Бот @%s запущен. Администратор: %s. Данные: %s" % (me["username"], ADMIN_ID, DATA_FILE))
    offset = DATA.get("offset", 0)
    while True:
        try:
            updates = API_CLIENT.call("getUpdates", timeout=35, offset=offset + 1, allowed_updates=["message"])
        except Exception as exc:
            print("getUpdates ошибка:", exc)
            time.sleep(3)
            continue
        for update in updates:
            offset = max(offset, update.get("update_id", offset))
            DATA["offset"] = offset
            try:
                handle_update(update)
            except Exception as exc:
                print("Ошибка обработки update:", exc)
        if updates:
            save_data()


if __name__ == "__main__":
    main()
