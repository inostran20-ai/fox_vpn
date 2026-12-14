# Fox VPN

Android-приложение (VPN-клиент в стиле HAPP) + Telegram-бот. Без своего
сервера раздачи: администратор загружает готовые конфигурации (vless, ss,
vmess, trojan) в бота, бот выдаёт каждому пользователю персональный
**ключ для входа** `FOX1-…`, а подписки пользователь создаёт прямо
в приложении.

## Как это работает

1. Администратор отправляет боту готовые конфиги: `/addconfig Мой пак` и
   следующим сообщением список ссылок (по одной в строке или через `;`).
2. Пользователь открывает бота → `/start` → получает **ключ для входа**.
   Конфигурации сжаты и зашиты внутрь ключа — никакой сервер не нужен.
3. Пользователь вставляет ключ в **Fox VPN** → «Вход по ключу». Серверы
   появляются в приложении.
4. В приложении можно создавать подписки в стиле HAPP: «+» → «Из серверов» →
   выбрать серверы → получится локальная подписка. Также можно добавить
   подписку по URL или свои конфиги вручную/через QR.

## Запуск бота (за 2 минуты)

Нужен Python 3.9+ (без pip-зависимостей):

```bash
BOT_TOKEN="123456:ABC-DEF..." ADMIN_ID=123456789 python3 bot/bot.py
```

- Токен — от [@BotFather](https://t.me/BotFather) (`/newbot`).
- `ADMIN_ID` — ваш chat ID (узнать: [@userinfobot](https://t.me/userinfobot)).

Команды администратора: `/addconfig <имя>`, `/packs`, `/use <имя>`,
`/del <имя>`, `/setdays <дней>` (срок ключа), `/setname <имя>` (название
подписки), `/users`, `/send <id|@user> <текст>`.

Данные хранятся в `bot_data.json` рядом с ботом (в git не коммитится).

> Токен бота храните в тайне и не коммитьте. Если он попал в открытый
> доступ — отзовите у @BotFather (`/revoke`) и выпустите новый.

## Fox VPN (клиент)

- **Вход по ключу:** вставка `FOX1-…` от бота, расшифровка локально, без сети.
- **Подписки в стиле HAPP:** локальные подписки из выбранных серверов,
  подписки по URL (base64), импорт vless/ss/vmess/trojan.
- **Протоколы:** VLESS, VMess, Trojan, Shadowsocks (SIP002), TLS, Reality, WS, gRPC.
- **Импорт конфигураций:** QR-код, буфер обмена, текст, «Поделиться», deep-links.
- **Ядро:** [Xray-core](https://github.com/XTLS/Xray-core) через [AndroidLibXrayLite](https://github.com/2dust/AndroidLibXrayLite) (`libv2ray.aar` в `apps/foxvpn/app/libs/`), arm64-v8a + armeabi-v7a (~34 МБ APK).
- **Защита:** R8-обфускация, release-сборка без debuggable, настройки шифруются AES-GCM ключом Android Keystore.
- **Дизайн:** тёмная тема в стиле HAPP — градиентная кнопка-«кольцо», карточки серверов с флагами и пингом.

## Сборка

Требуется Android Studio (JDK 17):

```bash
cd apps/foxvpn && ./gradlew :app:assembleRelease :app:testDebugUnitTest
```

APK подписывается ключом `keystore/fox-release.keystore` (PKCS12).
Готовый APK собирает GitHub Actions: см. [Releases](https://github.com/inostran20-ai/fox_vpn/releases).

## Структура

```
bot/bot.py             Telegram-бот: паки конфигов, выдача ключей входа FOX1-
apps/foxvpn/           клиент: parser/ (share-ссылки), core/ (Xray + VpnService),
                       sub/ (KeyCodec), store/ (профили, группы-подписки,
                       AES-GCM настройки), ui/ (Compose, HAPP-стиль)
keystore/              release-ключ подписи APK (PKCS12)
```

## Лицензии и авторство

- Код приложения и бота написан для этого репозитория.
- VPN-ядро: [Xray-core](https://github.com/XTLS/Xray-core) (MPL-2.0) и [AndroidLibXrayLite](https://github.com/2dust/AndroidLibXrayLite) (LGPL-3.0); бинарный AAR — официальный релиз `v26.12.11`.
