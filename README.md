# Fox VPN · Fox Subs

Два Android-приложения и мини-сервер в одном репозитории:

| Компонент | Назначение |
|---|---|
| `apps/foxvpn` | **Fox VPN** — VPN-клиент на ядре Xray (дизайн в стиле HAPP): регистрация по нику Telegram, поиск подписки по специальному ключу. |
| `apps/foxsubs` | **Fox Subs** — приложение выдачи подписок: заявки пользователей, планы (трафик/срок/цена), клиенты, выдача ключей. |
| `server/` | **Мини-сервер** (один Python-файл, без зависимостей): регистрация, выдача ключей, раздача подписок. |

## Как это работает

1. Пользователь в **Fox VPN** → «Подписки» → **Регистрация**: вписывает свой ник в Telegram (нужен адрес сервера в настройках).
2. Заявка уходит на сервер (`POST /api/register`).
3. Администратор в **Fox Subs** → **«Заявки»**: видит регистрацию (обновляется каждые 20 секунд), выбирает тариф и серверы, нажимает **«Выдать ключ»**.
4. Сервер создаёт подписку и специальный ключ (например `RUCCEQJ7PM`); админ пересылает его пользователю в Telegram.
5. Пользователь в Fox VPN → «Подписки» → **«Подписка по ключу»** вводит ключ — приложение забирает подписку с сервера (`GET /sub/{key}`) и добавляет все серверы.

Подписка — это набор ссылок через точку с запятой, например:

```
vless://aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee@203.0.113.10:39200?...; vless://FakeUser_FakePass_9x8y7z@...:443?...
```

## Сервер (за 2 минуты)

На любом VPS с Python 3.10+:

```bash
FOX_ADMIN_TOKEN="ваш-секрет" FOX_PORT=8080 python3 server/app.py
```

- Данные хранятся в `fox_data.json` рядом с запуском.
- API: `POST /api/register`, `GET /api/registrations` (заголовок `X-Admin-Token`), `POST /api/issue`, `GET /sub/{key}`.
- В обоих приложениях укажите адрес сервера (`http://IP:8080`), в Fox Subs — ещё и админ-токен.

## Fox VPN (клиент)

- **Протоколы:** VLESS, VMess, Trojan, Shadowsocks (SIP002), TLS, Reality, WS, gRPC, HTTP-обфускация.
- **Регистрация и ключи:** заявка по TG-нику, загрузка подписки по специальному ключу.
- **Импорт конфигураций:** QR-код, буфер обмена, текст, URL-подписки (base64), «Поделиться», deep-links.
- **Ядро:** [Xray-core](https://github.com/XTLS/Xray-core) через [AndroidLibXrayLite](https://github.com/2dust/AndroidLibXrayLite) (готовый `libv2ray.aar` в `apps/foxvpn/app/libs/`).
- **Дизайн:** тёмная тема в стиле HAPP — градиентная кнопка-«кольцо», карточки серверов с флагами и пингом.

## Fox Subs (выдача подписок)

- **Заявки:** список регистраций с автобновлением, выдача ключа в 2 клика (тариф + серверы).
- **Планы:** трафик ГБ (0 — безлимит), срок, цена.
- **Подписки:** статусы (активна / истекла / трафик исчерпан / пауза), продление, добавление трафика, приостановка; выдача base64/QR.
- **Серверы:** импорт пачкой `vless://`/`ss://`/`vmess://`/`trojan://`.
- **Резервная копия:** экспорт/импорт JSON.

## Сборка

Требуется Android Studio (JDK 17):

```bash
cd apps/foxvpn  && ./gradlew :app:assembleDebug :app:testDebugUnitTest
cd apps/foxsubs && ./gradlew :app:assembleDebug :app:testDebugUnitTest
```

Готовые APK собирает GitHub Actions: см. [Releases](https://github.com/inostran20-ai/fox_vpn/releases).

## Структура

```
server/app.py          мини-сервер (stdlib Python): регистрация, ключи, /sub/{key}
apps/foxvpn/           клиент: parser/ (share-ссылки), core/ (Xray + VpnService),
                       net/ (подписки, регистрация, ключи), ui/ (Compose, HAPP-стиль)
apps/foxsubs/          админка: logic/, model/, net/ (AdminApi), ui/ (обзор, заявки,
                       подписки, клиенты, планы, серверы, настройки)
```

## Лицензии и авторство

- Код приложений и сервера написан для этого репозитория.
- VPN-ядро: [Xray-core](https://github.com/XTLS/Xray-core) (MPL-2.0) и [AndroidLibXrayLite](https://github.com/2dust/AndroidLibXrayLite) (LGPL-3.0); бинарный AAR — официальный релиз `v26.12.11`.
