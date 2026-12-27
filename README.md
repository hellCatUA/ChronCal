# ChronCal

<img src="images/chroncal-icon.svg" width="112" alt="Іконка ChronCal">

Календар для Android із вбудованим CalDAV. Попереду миттєвий синк із Nextcloud, час у дорозі й вигляд у дусі Samsung Calendar. Що вже зроблено і що далі, написано в [PLAN.md](PLAN.md).

ChronCal зроблено на основі [KashCal](https://github.com/KashCal/KashCal) від OneKash Labs. Це окремий застосунок: OneKash Labs його не випускає і за нього не відповідає. Назва й іконка KashCal є їхніми торговими марками.

## Встановлення

1. Відкрийте [збірки гілки `main`](https://github.com/hellCatUA/ChronCal/actions/workflows/debug-apk.yml?query=branch%3Amain+is%3Asuccess) й виберіть найновішу із зеленою позначкою. Збірки інших гілок не перевірені.
2. Унизу сторінки, в розділі Artifacts, завантажте архів `ChronCal-…-debug`. Для цього треба ввійти в GitHub. Архів зберігається 30 днів; якщо його вже немає, зберіть новий кнопкою Run workflow.
3. Розпакуйте архів і відкрийте APK на телефоні з Android 12 або новішим. Телефон попросить дозволити встановлення з цього джерела, а на Samsung може знадобитися вимкнути Auto Blocker у налаштуваннях безпеки.

ChronCal стає поруч із KashCal, дані в них окремі. Якщо вмикаєте автоматичні копії календарів, дайте ChronCal свою теку: файли в обох застосунків звуться однаково й перезаписали б одні одних.

Щоб нова збірка ставилася поверх старої, у репозиторії має бути секрет `DEBUG_KEYSTORE_BASE64` з ключем підпису. Без нього стару версію доведеться спершу видалити, а разом із нею зникнуть локальні календарі з усіма подіями, облікові записи й налаштування. Збережіть копію ключа й поза GitHub: показати секрет удруге він не може.

## Збірка

Потрібні JDK 21 і Android SDK 37.

```bash
./gradlew assembleDebug
```

Тести:

```bash
./gradlew testDebugUnitTest :icaldav-core:test :vcard-core:test
```

Іконки малює скрипт `images/make_launcher_icons.py`.

## Ліцензія

[Apache License 2.0](LICENSE). Авторські права KashCal і сторонніх бібліотек перелічено в [NOTICE](NOTICE).

---

ChronCal is an Android calendar app with built-in CalDAV sync, made from [KashCal](https://github.com/KashCal/KashCal) by OneKash Labs under the Apache License 2.0 and modified since. It is a separate app, not made or endorsed by OneKash Labs. The KashCal name and icon are their trademarks.
