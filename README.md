# Fox VPN · Fox Subs

Два Android-приложения в одном репозитории:

| Проект | Назначение |
|---|---|
| `apps/foxvpn` | **Fox VPN** — VPN-клиент на ядре Xray для запуска конфигураций `vless://`, `ss://`, `vmess://`, `trojan://` (в том числе по подписке). |
| `apps/foxsubs` | **Fox Subs** — приложение для выдачи подписок: планы (трафик, срок, цена), клиенты, генерация подписочных конфигураций (base64 + QR). |

## Fox VPN (клиент)

- **Протоколы:** VLESS, VMess, Trojan, Shadowsocks (SIP002), TLS, Reality, WS, gRPC, HTTP-обфускация.
- **Импорт конфигураций:** из буфера обмена, по QR-коду (камера), из произвольного текста, по подписке (base64-список ссылок по URL), через «Поделиться» из других приложений и по клику на ссылку.
- **Подписки:** несколько URL-подписок с ручным и автоматическим (при запуске, если данные старше часа) обновлением.
- **Ядро:** [Xray-core](https://github.com/XTLS/Xray-core) через [AndroidLibXrayLite](https://github.com/2dust/AndroidLibXrayLite) (готовый `libv2ray.aar` в `apps/foxvpn/app/libs/`).
- **VPN-режим:** `VpnService` с TUN-инбундом Xray, счётчик трафика (uplink/downlink), уведомление, приватные подсети в обход туннеля.
- **Пинг серверов:** TCP-замер задержки по кнопке на карточке сервера.
- **Дизайн:** travel-стиль — крупные градиентные hero-карточки, скругления 28dp, палитра «лисий оранжевый + бирюза», тёмная/светлая тема, нижняя навигация (Главная / Серверы / Подписки / Настройки).

## Fox Subs (выдача подписок)

- **Планы:** название, трафик ГБ (0 — безлимит), срок в днях, цена, описание.
- **Клиенты:** имя, контакт, заметка; защита от удаления при активных подписках.
- **Подписки:** выдача клиенту по плану с выбором серверов; статусы `активна / истекла / трафик исчерпан / пауза` (вычисляются автоматически); фильтры по статусу.
- **Операции:** продление (+7/+14/+30/+90 дней), добавление трафика (+10/+50/+100 ГБ), сброс счётчика, приостановка.
- **Выдача:** base64-конфиг из выбранных серверов, QR-код, «поделиться» текстом, копирование; опциональный базовый URL для будущей раздачи по ссылке `база/токен`.
- **Серверы:** импорт пачкой ссылок vless/ss/vmess/trojan или base64-подписки.
- **Резервная копия:** экспорт/импорт всего JSON-ом.

## Сборка

Требуется Android Studio (JDK 17). Каждый проект собирается независимо:

```bash
cd apps/foxvpn
./gradlew :app:assembleDebug      # APK: apps/foxvpn/app/build/outputs/apk/debug/

cd ../foxsubs
./gradlew :app:assembleDebug
```

Unit-тесты:

```bash
cd apps/foxvpn  && ./gradlew :app:testDebugUnitTest
cd apps/foxsubs && ./gradlew :app:testDebugUnitTest
```

Важно: библиотека `libv2ray.aar` (~60 МБ) закоммичена в `apps/foxvpn/app/libs/`, поэтому клон репозитория тяжёлый, но проект собирается «из коробки» без сборки Go-кода.

## Структура

```
apps/
  foxvpn/
    app/src/main/java/com/fox/vpn/
      parser/    разбор и генерация share-ссылок (vless/ss/vmess/trojan)
      core/      FoxVpnService (VpnService + TUN) и генератор JSON-конфига Xray
      net/       загрузчик подписок (HTTP + base64)
      store/     хранение профилей/подписок/настроек (Gson + SharedPreferences)
      ui/        Compose UI (тема, навигация, экраны), QR-генерация
      util/      Base64-утилиты
    app/src/test/  unit-тесты парсера и генератора конфига
  foxsubs/
    app/src/main/java/com/fox/subs/
      logic/     чистая бизнес-логика подписок (статусы, срок, трафик, payload)
      model/     Plan / Client / ServerConfig / Subscription / AdminSettings
      parser/    извлечение share-URI из текста и base64
      store/     хранение данных (Gson + SharedPreferences), экспорт/импорт
      ui/        Compose UI (обзор, подписки, клиенты, планы, серверы, настройки)
    app/src/test/  unit-тесты логики и парсера
```

## Лицензии и авторство

- Код приложений написан для этого репозитория.
- VPN-ядро: [Xray-core](https://github.com/XTLS/Xray-core) (MPL-2.0) и его Android-обвязка [AndroidLibXrayLite](https://github.com/2dust/AndroidLibXrayLite) (LGPL-3.0); бинарный AAR взят из официального релиза `v26.12.11`.
- Формат share-ссылок — де-факто стандарт, используемый открытыми клиентами (v2rayNG и др.); парсер написан с нуля.
