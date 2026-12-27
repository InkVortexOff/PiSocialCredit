# PiSocialCredit

[![Paper](https://img.shields.io/badge/Paper-26.2-2f6fb3?style=flat-square)](https://papermc.io/)
![Minecraft](https://img.shields.io/badge/Minecraft-26.2-3fa34d?style=flat-square)
![Java](https://img.shields.io/badge/Java-21-orange?style=flat-square)
![Version](https://img.shields.io/badge/version-1.3.0-blue?style=flat-square)

Социальный кредит для Paper-сервера: репутация игроков, эффекты за высокий кредит, место в таб-листе, топы и PlaceholderAPI. Работает автономно, а с PiQuest начисляет кредит за достижения; данные хранятся в SQLite.

[Скачать последний релиз](https://github.com/InkVortexOff/PiSocialCredit/releases/latest) · [Все релизы](https://github.com/InkVortexOff/PiSocialCredit/releases) · [Сообщить о проблеме](https://github.com/InkVortexOff/PiSocialCredit/issues)

## Возможности

- **Репутация игроков** — начисление и списание кредита, просмотр счёта.
- **Награды** — `rewards` за вход и время игры (с кулдауном).
- **Эффекты** — за достижение порога (100 — удача, 200 — спешка) с настройкой амплификатора.
- **Таб-лист** — отображение кредита в списке игроков.
- **Анти-мультиаккаунт** — штраф и уведомление администраторам при заходе с одного IP.
- **PlaceholderAPI** — плейсхолдеры кредита.
- **Аудит** — все изменения кредита пишутся в лог.
- **SQLite** — надёжное хранение, драйвер уже внутри jar.

## Команды

| Команда | Описание |
| --- | --- |
| `/pisc add <ник> <количество>` | Начислить кредит (алиасы: `psc`, `pisocialcredit`, `PiSC`) |
| `/pisc remove <ник> <количество>` | Списать кредит |
| `/pisc score <ник>` | Показать счёт игрока |
| `/pisc reload` | Перезагрузить конфигурацию |

## Права

| Право | Назначение |
| --- | --- |
| `pisc.use` | Базовые команды (по умолчанию все) |
| `pisc.check` | Просмотр счёта |
| `pisc.score` | Просмотр счёта |
| `pisc.admin` | Управление кредитами и перезагрузка |

## Установка

1. Скачайте `PiSocialCredit-1.3.0.jar` со страницы релизов.
2. Положите jar в папку `plugins/` сервера Paper.
3. Установите библиотеку [PiLib](https://github.com/InkVortexOff/PiLib).
4. По желанию установите PlaceholderAPI.
5. Запустите сервер и настройте `plugins/PiSocialCredit/config.yml`.

## Конфигурация

```yaml
settings:
  effect-update-seconds: 5

tab-list:
  enabled: true
  format: "&7{player} &8[&6{credit}&8]"

effects:
  - enabled: true
    threshold: 100
    type: LUCK
    amplifier: 0

rewards:
  - event: join
    reward: 1

anti-alt:
  enabled: false
  max-accounts-per-ip: 2
  penalty: -5
```

## Сборка из исходников

```bash
mvn clean package
```

Готовый jar появится в `target/PiSocialCredit-1.3.0.jar`. Перед сборкой установите `pi-lib` (`mvn install`).

## Автор

Разработано студией **InkVortexOff** — автор **f1xal**.

## Лицензия

MIT — см. файл [LICENSE](LICENSE).
