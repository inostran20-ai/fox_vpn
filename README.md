# Fox VPN · Fox Subs

Два Android-приложения и Telegram-бот. Схема **без своего сервера раздачи**:
конфигурации зашиты внутрь самодостаточного ключа `FOX1-…`, который бот
выдаёт пользователю прямо в Telegram.

| Компонент | Назначение |
|---|---|
| `apps/foxvpn` | **Fox VPN** — VPN-клиент на ядре Xray (дизайн в стиле HAPP), вход по ключу `FOX1-…` (vless, ss, vmess, trojan). |
| `apps/foxsubs` | **Fox Subs** — админ-приложение: планы (трафик/срок/цена), клиенты, серверы, генерация ключей, отправка ключей через бота. |
| `bot/bot.py` | **Telegram-бот** — хранит готовые конфигурации и выдаёт каждому пользователю персональный ключ `FOX1-…` по `/start`. |

## Как это работает

1. Пользователь открывает вашего бота и нажимает **Start** → бот выдаёт ему персональный ключ `FOX1-…` (срок задаётся командой `/setdays`).
2. Пользователь вставляет ключ в **Fox VPN** → «Вход по ключу». Конфигурации (vless/ss/… сжаты и зашиты внутри ключа) расшифровываются локально — никакой сервер не нужен.
3. Администратор управляет наборами конфигураций командами бота (`/addconfig`, `/packs`, `/use`…) или через **Fox Subs** (планы, клиенты, выдача ключей, отправка ботом прямо пользователю).

Секретов в репозитории нет: токен бота и ID администратора задаются
переменными окружения / настройками приложений, данные бота (`bot_data.json`)
и конфигурации остаются только на вашей машине.

## Запуск бота (за 2 минуты)

Нужен Python 3.9+ (без pip-зависимостей):

1. Создайте бота у [@BotFather](https://t.me/BotFather) → `/newbot` → скопируйте токен.
2. Узнайте свой chat ID (например, у [@userinfobot](https://t.me/userinfobot)).
3. Запустите:

```bash
BOT_TOKEN="123456:ABC-DEF..." ADMIN_ID=123456789 python3 bot/bot.py
```

4. В чате с ботом (вы — администратор):
   - `/addconfig Мой пак` → следующим сообщением пришлите конфиги (по одному
     в строке или через `;`): `vless://…`, `ss://…`, `vmess://…`, `trojan://…`
   - `/setdays 30` — срок ключей, `/setname Fox VPN` — название подписки.
5. Пользователи нажимают Start у бота и сразу получают ключ.

Команды: `/packs`, `/use <имя>`, `/del <имя>`, `/users`, `/send <id|@user> <текст>`.

> Держите токен в тайне: если репозиторий публичный, никогда не вписывайте
> токен в код или `bot_data.json`. Если токен всё же попал в открытый доступ —
> отзовите его у @BotFather (`/revoke`) и выпустите новый.

## Fox VPN (клиент)

- **Вход по ключу:** вставка `FOX1-…` от бота/администратора, расшифровка локально, без сети.
- **Протоколы:** VLESS, VMess, Trojan, Shadowsocks (SIP002), TLS, Reality, WS, gRPC.
- **Импорт конфигураций:** QR-код, буфер обмена, текст, URL-подписки (base64), «Поделиться», deep-links.
- **Ядро:** [Xray-core](https://github.com/XTLS/Xray-core) через [AndroidLibXrayLite](https://github.com/2dust/AndroidLibXrayLite) (готовый `libv2ray.aar` в `apps/foxvpn/app/libs/`), только arm64-v8a + armeabi-v7a (~34 МБ APK).
- **Защита:** R8-обфускация, release-сборка без debuggable, настройки шифруются AES-GCM ключом Android Keystore.
- **Дизайн:** тёмная тема в стиле HAPP — градиентная кнопка-«кольцо», карточки серверов с флагами и пингом.

## Fox Subs (админка)

- **Заявки:** список пользователей бота (long polling), выдача ключа в 2 клика (тариф + серверы), отправка ключа ботом прямо в Telegram.
- **Планы:** трафик ГБ (0 — безлимит), срок, цена.
- **Подписки:** статусы, продление, добавление трафика, пауза; base64/QR.
- **Серверы:** импорт пачкой `vless://`/`ss://`/`vmess://`/`trojan://`.
- В настройках впишите тот же токен бота и свой chat ID.
- **Резервная копия:** экспорт/импорт JSON.

## Сборка

Требуется Android Studio (JDK 17):

```bash
cd apps/foxvpn  && ./gradlew :app:assembleRelease :app:testDebugUnitTest
cd apps/foxsubs && ./gradlew :app:assembleRelease :app:testDebugUnitTest
```

APK подписываются ключом `keystore/fox-release.keystore` (PKCS12).
Готовые APK собирает GitHub Actions: см. [Releases](https://github.com/inostran20-ai/fox_vpn/releases).

## Структура

```
bot/bot.py             Telegram-бот: паки конфигов, выдача ключей FOX1-, пользователи
apps/foxvpn/           клиент: parser/ (share-ссылки), core/ (Xray + VpnService),
                       sub/ (KeyCodec), ui/ (Compose, HAPP-стиль)
apps/foxsubs/          админка: logic/, model/, net/ (BotApi), sub/ (KeyCodec), ui/
keystore/              release-ключ подписи APK (PKCS12)
```

## Лицензии и авторство

- Код приложений и бота написан для этого репозитория.
- VPN-ядро: [Xray-core](https://github.com/XTLS/Xray-core) (MPL-2.0) и [AndroidLibXrayLite](https://github.com/2dust/AndroidLibXrayLite) (LGPL-3.0); бинарный AAR — официальный релиз `v26.12.11`.
