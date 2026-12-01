<div align="center">
  <img src="docs/app_icon.svg" width="96" alt="Иконка Дневник МЭШ Expressive" />
  <h1>Дневник МЭШ Expressive</h1>
  <p><strong>Школьные дела — собраны в одном удобном приложении.</strong></p>
  <p>Оценки, расписание, домашние задания и сервисы для МЭШ, Дневник.ру и поддерживаемых региональных систем «Моя школа» — с выразительным интерфейсом Material 3.</p>
  <p>
    <a href="https://github.com/Mihabomber/mesh_expressive/releases/latest"><img src="https://img.shields.io/github/v/release/Mihabomber/mesh_expressive?label=последний%20релиз&color=7654D6" alt="Последний релиз" /></a>
    <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84" alt="Android 8.0 и новее" />
    <img src="https://img.shields.io/badge/Kotlin-1.9.23-7F52FF" alt="Kotlin 1.9.23" />
    <img src="https://img.shields.io/badge/Material_3-Expressive-6750A4" alt="Material 3 Expressive" />
    <a href="LICENSE"><img src="https://img.shields.io/badge/лицензия-MIT-59636E" alt="Лицензия MIT" /></a>
  </p>
</div>

---

## Приложение изнутри

<p align="center">
  <img src="docs/screenshots/dashboard.png" width="29%" alt="Главный экран приложения" />
  <img src="docs/screenshots/dock_v3.png" width="29%" alt="Расписание в приложении" />
  <img src="docs/screenshots/dock_v3_clean.png" width="29%" alt="Домашние задания в приложении" />
</p>
<p align="center">
  <img src="docs/screenshots/marks.png" width="29%" alt="Экран оценок" />
  <img src="docs/screenshots/services.png" width="29%" alt="Школьные сервисы" />
</p>

Скриншоты интерфейса приложения из [`docs/screenshots`](docs/screenshots/). На главном экране используются демонстрационные данные.

## Что умеет приложение

- **Оценки:** отметки по предметам и периодам, средний и средневзвешенный балл, история и калькулятор оценок.
- **Расписание:** дни и уроки, домашняя работа, детали занятий и прикреплённые материалы.
- **Домашние задания:** фильтры по сроку и статусу, материалы и задания ЦДЗ.
- **Школьные сервисы:** посещаемость, питание, портфолио, одноклассники, рейтинги, подарки и другие разделы — доступность зависит от региона и учётной записи.
- **Несколько систем:** поддержка МЭШ, Дневник.ру и выбранных региональных конфигураций «Моя школа».
- **Оформление:** темы и настройки внешнего вида на базе Material 3 Expressive.

> Доступные функции зависят от региона, типа аккаунта и возможностей исходного сервиса. Это сторонний клиент, не официальный продукт МЭШ, Дневник.ру или «Моя школа».

## Приватность

В проекте нет встроенных рекламных и аналитических SDK. Данные аккаунта и локальные настройки хранятся на устройстве; для секретов сессии используется Android EncryptedSharedPreferences.

## Технологии

- Kotlin, Android Jetpack Compose
- Material 3 Expressive
- MVVM, Coroutines и StateFlow
- Retrofit, OkHttp и Gson
- Gradle Kotlin DSL

## Сборка

Требуется JDK 17 и Android SDK. Чтобы собрать APK:

```bash
git clone https://github.com/Mihabomber/mesh_expressive.git
cd mesh_expressive
./gradlew assembleRelease
```

APK будет в `app/build/outputs/apk/release/`.

## Лицензия

Проект распространяется по лицензии [MIT](LICENSE).
