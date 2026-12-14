#!/usr/bin/env python3
"""
Converter — превращает конфигурации пользователя (vless://, ss://, vmess://,
trojan://, hysteria2://, tuic:// и др.) в управляемую подписку, которую
понимают HAPP, V2RayTun, v2rayNG, NekoBox, Streisand и другие клиенты.

Форматы подписки:
  plain   — по одной ссылке в строке
  base64  — base64 от plain (стандарт v2ray-подписок, используется большинством
            клиентов при импорте из файла или буфера обмена)

Использование как скрипта:

    python3 converter.py configs.txt                # base64 в stdout
    python3 converter.py configs.txt --plain        # plain text в stdout
    cat links.txt | python3 converter.py - > sub.txt

Использование как библиотеки (бот импортирует extract_links/to_base64):

    from converter import extract_links, to_base64
    links = extract_links(text)
    subscription = to_base64(links)
"""

import argparse
import base64
import json
import re
import sys
from urllib.parse import urlparse, unquote

SUPPORTED_SCHEMES = (
    "vless://",
    "vmess://",
    "trojan://",
    "ss://",
    "hysteria2://",
    "hy2://",
    "hysteria://",
    "tuic://",
    "socks://",
    "http://",
    "https://",
)


def extract_links(text):
    """Достаёт ссылки поддерживаемых протоколов из произвольного текста.

    Ссылки могут быть разделены переводами строк, «;», пробелами, запятыми
    или обёрнуты в кавычки. Дубликаты убираются, порядок сохраняется.
    """
    if not text:
        return []
    links, seen = [], set()
    for candidate in re.split(r"[\s;]+", text):
        candidate = candidate.strip().strip(",").strip('"').strip("'").strip()
        if not candidate or "://" not in candidate:
            continue
        scheme = candidate.split("://", 1)[0].lower() + "://"
        if scheme not in SUPPORTED_SCHEMES:
            continue
        if candidate in seen:
            continue
        seen.add(candidate)
        links.append(candidate)
    return links


def to_plain(links):
    """Подписка в виде простого списка ссылок (по одной в строке)."""
    return "\n".join(links)


def to_base64(links):
    """Подписка в стандартном base64-формате (v2ray/HAPP/V2RayTun/v2rayNG)."""
    return base64.b64encode(to_plain(links).encode("utf-8")).decode("ascii")


def from_base64(text):
    """Обратно: base64-подписка -> список ссылок (для проверки/правки)."""
    text = "".join(text.split())
    padding = "=" * ((4 - len(text) % 4) % 4)
    raw = base64.b64decode(text + padding).decode("utf-8", "replace")
    return extract_links(raw)


def _fragment_label(link):
    fragment = urlparse(link).fragment
    if fragment:
        return unquote(fragment)[:60]
    return ""


def summarize(links):
    """Короткое описание набора: сколько и каких серверов, имена из #."""
    counts = {}
    for link in links:
        scheme = link.split("://", 1)[0].lower()
        counts[scheme] = counts.get(scheme, 0) + 1
    parts = ["%s: %d" % (scheme, count) for scheme, count in sorted(counts.items())]
    names = [_fragment_label(link) for link in links]
    names = [name for name in names if name]
    preview = ", ".join(names[:5]) + ("…" if len(names) > 5 else "")
    summary = "Конфигураций: %d (%s)" % (len(links), ", ".join(parts))
    if preview:
        summary += "\nСерверы: " + preview
    return summary


def main(argv=None):
    parser = argparse.ArgumentParser(
        description="Конфиги -> управляемая подписка (base64/plain) для HAPP, V2RayTun и др."
    )
    parser.add_argument("input", help="файл с конфигами или - для stdin")
    parser.add_argument("--plain", action="store_true", help="вывести plain-список вместо base64")
    parser.add_argument("-o", "--output", help="файл для результата (по умолчанию stdout)")
    args = parser.parse_args(argv)

    if args.input == "-":
        text = sys.stdin.read()
    else:
        with open(args.input, "r", encoding="utf-8") as fh:
            text = fh.read()

    links = extract_links(text)
    if not links:
        print("Не найдено ни одной поддерживаемой ссылки.", file=sys.stderr)
        return 1

    print(summarize(links), file=sys.stderr)
    result = to_plain(links) if args.plain else to_base64(links)

    if args.output:
        with open(args.output, "w", encoding="utf-8") as fh:
            fh.write(result)
        print("Сохранено: %s" % args.output, file=sys.stderr)
    else:
        print(result)
    return 0


if __name__ == "__main__":
    sys.exit(main())
