#!/usr/bin/env python3
"""
Fox VPN key bot — выдаёт пользователям ключи подписки FOX1- из готовых
наборов конфигураций (vless://, ss://, vmess://, trojan://).

Ключ самодостаточный: конфигурации сжаты (raw DEFLATE) и зашиты внутрь,
клиент Fox VPN расшифровывает его локально — сервер раздачи не нужен.

Запуск (токен и ID администратора передаются через переменные окружения,
в коде никаких секретов нет):

    BOT_TOKEN="123456:ABC..." ADMIN_ID=7631000000 python3 bot/bot.py

Данные (паки конфигураций, пользователи) хранятся в bot_data.json рядом
с запуском — добавьте файл в .gitignore и никогда не коммитьте его.

Команды администратора:
    /addconfig <имя>  — следующим сообщением прислать конфиги (по одному
                        в строке или через ";"), они станут активным паком
    /packs            — список паков
    /use <имя>        — сделать пак активным
    /del <имя>        — удалить пак
    /setdays <N>      — срок действия ключа в днях (по умолчанию 30)
    /setname <имя>    — название подписки внутри ключа (видит клиент)
    /users            — список пользователей бота
    /send <id|@user> <текст> — написать пользователю от имени бота

Команды пользователя:
    /start, /key      — получить ключ подписки
    /help             — помощь
"""

import base64
import json
import os
import sys
import time
import urllib.request
import zlib

BOT_TOKEN = os.environ.get("BOT_TOKEN", "").strip()
ADMIN_ID = int(os.environ.get("ADMIN_ID", "0"))
DATA_FILE = os.environ.get("BOT_DATA", os.path.join(os.path.dirname(os.path.abspath(__file__)), "bot_data.json"))
DEFAULT_DAYS = int(os.environ.get("KEY_DAYS", "30"))
API = "https://api.telegram.org/bot" + BOT_TOKEN

if not BOT_TOKEN or not ADMIN_ID:
    print("Задайте переменные окружения BOT_TOKEN и ADMIN_ID, например:")
    print('  BOT_TOKEN="123456:ABC-DEF" ADMIN_ID=123456789 python3 bot/bot.py')
    sys.exit(1)


# ---------------------------------------------------------------- data store

DEFAULT_DATA = {
    "packs": {},            # name -> {"links": [...], "added": epoch}
    "active": "",           # активный пак
    "users": {},            # str(chat_id) -> {...}
    "settings": {"days": DEFAULT_DAYS, "key_name": "Fox VPN"},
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
    data = json.loads(json.dumps(DEFAULT_DATA))  # deep copy defaults
    data.update({k: v for k, v in saved.items() if k in DEFAULT_DATA})
    return data


DATA = load_data()


def save_data():
    tmp = DATA_FILE + ".tmp"
    with open(tmp, "w", encoding="utf-8") as fh:
        json.dump(DATA, fh, ensure_ascii=False, indent=1)
    os.replace(tmp, DATA_FILE)


# ------------------------------------------------------------- FOX1- key codec
# Совместимо с KeyCodec.kt в обоих приложениях:
# FOX1-<base64url(raw-deflate(json))>, json = {"v":1,"n":name,"e":expiresMs,"p":payload}


def encode_key(payload, name, expires_at_ms):
    raw = json.dumps(
        {"v": 1, "n": name, "e": expires_at_ms, "p": payload},
        ensure_ascii=False,
        separators=(",", ":"),
    ).encode("utf-8")
    compressor = zlib.compressobj(9, zlib.DEFLATED, -15)
    packed = compressor.compress(raw) + compressor.flush()
    return "FOX1-" + base64.urlsafe_b64encode(packed).decode("ascii").rstrip("=")


def build_key(user):
    pack = DATA["packs"].get(DATA["active"])
    if not pack or not pack["links"]:
        return None
    days = int(DATA["settings"].get("days", DEFAULT_DAYS))
    name = DATA["settings"].get("key_name", "Fox VPN")
    expires_ms = int((time.time() + days * 86400) * 1000)
    payload = "\n".join(pack["links"])
    return encode_key(payload, name, expires_ms)


# ------------------------------------------------------------ Telegram Bot API


def call(method, timeout=40, **params):
    body = json.dumps(params).encode("utf-8")
    request = urllib.request.Request(
        API + "/" + method,
        data=body,
        headers={"Content-Type": "application/json; charset=utf-8"},
    )
    with urllib.request.urlopen(request, timeout=timeout) as response:
        answer = json.loads(response.read().decode("utf-8"))
    if not answer.get("ok"):
        raise RuntimeError(answer.get("description", "unknown error"))
    return answer.get("result")


def send(chat_id, text):
    try:
        call("sendMessage", chat_id=chat_id, text=text[:4000])
    except Exception as exc:
        print("sendMessage ->", chat_id, "ошибка:", exc)


def is_admin(message):
    return message.get("from", {}).get("id") == ADMIN_ID


# --------------------------------------------------------------- bot commands

PENDING_ADD = None  # имя пака, который ждём следующим текстом от админа


def user_label(user):
    username = user.get("username")
    name = " ".join(x for x in [user.get("first_name"), user.get("last_name")] if x)
    return "@" + username if username else (name or str(user.get("id")))


def issue_to_user(chat_id, user):
    key = build_key(user)
    if key is None:
        send(chat_id, "Конфигурации ещё не загружены. Ожидайте — администратор скоро их добавит.")
        return
    days = DATA["settings"].get("days", DEFAULT_DAYS)
    record = DATA["users"].setdefault(str(chat_id), {})
    record.update(
        {
            "id": user.get("id"),
            "username": user.get("username", ""),
            "name": user_label(user),
            "since": record.get("since", int(time.time())),
            "last_key": int(time.time()),
        }
    )
    save_data()
    send(
        chat_id,
        "🔑 Ваш ключ для входа в Fox VPN (действует %d дней):\n\n%s\n\n"
        "Скопируйте ключ целиком и вставьте в приложении Fox VPN → «Вход по ключу». "
        "После входа подписки с готовыми серверами можно создавать прямо в приложении." % (days, key),
    )
    send(ADMIN_ID, "🆕 %s (id %s) получил ключ (пак «%s»)." % (user_label(user), chat_id, DATA["active"]))


def handle_user(message, text):
    chat_id = message["chat"]["id"]
    if text in ("/start", "/key", "/help"):
        issue_to_user(chat_id, message["from"])
    else:
        send(chat_id, "Отправьте /start, чтобы получить ключ подписки.")


def handle_admin(message, text):
    global PENDING_ADD
    chat_id = message["chat"]["id"]

    if PENDING_ADD is not None:
        import re

        links = [ln.strip() for ln in re.split(r"[\r\n;]+", text) if "://" in ln]
        if links:
            DATA["packs"][PENDING_ADD] = {"links": links, "added": int(time.time())}
            DATA["active"] = PENDING_ADD
            save_data()
            send(chat_id, "✅ Пак «%s» сохранён: конфигураций %d, он теперь активный." % (PENDING_ADD, len(links)))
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
            send(chat_id, "Активный пак: «%s»." % name)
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
    elif text.startswith("/setdays"):
        try:
            days = int(text.split()[1])
            DATA["settings"]["days"] = days
            save_data()
            send(chat_id, "Срок действия ключей: %d дней." % days)
        except (IndexError, ValueError):
            send(chat_id, "Использование: /setdays <дней>")
    elif text.startswith("/setname"):
        parts = text.split(maxsplit=1)
        if len(parts) < 2:
            send(chat_id, "Использование: /setname <название подписки>")
            return
        DATA["settings"]["key_name"] = parts[1].strip()
        save_data()
        send(chat_id, "Название подписки: «%s»." % parts[1].strip())
    elif text.startswith("/users"):
        if not DATA["users"]:
            send(chat_id, "Пользователей пока нет.")
            return
        lines = []
        for record in DATA["users"].values():
            when = time.strftime("%d.%m.%Y %H:%M", time.localtime(record.get("last_key", 0)))
            lines.append("• %s (id %s) — ключ: %s" % (record.get("name"), record.get("id"), when))
        send(chat_id, "\n".join(lines))
    elif text.startswith("/send"):
        parts = text.split(maxsplit=2)
        if len(parts) < 3:
            send(chat_id, "Использование: /send <id|@username> <текст>")
            return
        target, body = parts[1].strip(), parts[2]
        chat = None
        for record in DATA["users"].values():
            if str(record.get("id")) == target.lstrip("@") or record.get("username") == target.lstrip("@"):
                chat = record.get("id")
                break
        if chat is None:
            send(chat_id, "Пользователь не найден среди тех, кто нажимал /start. /users — список.")
        else:
            send(chat, body)
            send(chat_id, "Отправлено.")
    elif text.startswith("/id"):
        send(chat_id, "Ваш chat ID: %s" % chat_id)
    else:
        send(chat_id, "Команды админа: /addconfig, /packs, /use, /del, /setdays, "
                      "/setname, /users, /send, /id")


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
    me = call("getMe", timeout=15)
    print("Бот @%s запущен. Администратор: %s. Данные: %s" % (me["username"], ADMIN_ID, DATA_FILE))
    offset = DATA.get("offset", 0)
    while True:
        try:
            updates = call("getUpdates", timeout=30, offset=offset + 1, allowed_updates=["message"])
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
