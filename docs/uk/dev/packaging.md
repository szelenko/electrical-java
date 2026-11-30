# Пакування

Автономний дистрибутив: урізаний JRE (`jlink`), вбудований у програму, пакується `jpackage` або задачами крос-збірки. Кінцевим користувачам Java не потрібна.

```bash
./gradlew :app:jlink         # урізаний образ середовища (вбудований JRE) -> app/build/image
./gradlew :app:jpackageImage # образ застосунку з лаунчером -> app/build/jpackage
./gradlew :app:jpackage      # нативний інсталятор для ОС хоста -> app/build/jpackage
./gradlew :app:dist          # .deb + AppImage + Windows setup + SHA256SUMS.txt -> app/build/dist
```

Назва програми й постачальник — «Electrical»; піктограми інсталяторів лежать у `app/src/packaging/icons`. Є два SVG-джерела: `electrical.svg` (повна піктограма, від 48 px) і `electrical-small.svg` (спрощений гліф, 16–32 px). PNG, багаторозмірний `electrical.ico` (16, 32, 48, 64, 128, 256 px) і піктограми вікна (ресурси class path у `app/src/main/resources/app/electrical/app/icons`) генеруються за допомогою ImageMagick; `docs/assets/favicon.svg` — копія малого гліфа. Перегенерація:

```bash
cd app/src/packaging/icons
cp electrical-small.svg ../../../../docs/assets/favicon.svg
convert -background none -density 384 electrical.svg -resize 512x512 -strip PNG32:electrical-512.png
convert -background none -density 384 electrical.svg -resize 256x256 -strip PNG32:electrical-256.png
T=$(mktemp -d)
for s in 16 32; do convert -background none -density 384 electrical-small.svg -resize ${s}x${s} -strip PNG32:$T/$s.png; done
for s in 48 64 128 256; do convert -background none -density 384 electrical.svg -resize ${s}x${s} -strip PNG32:$T/$s.png; done
convert $T/16.png $T/32.png $T/48.png $T/64.png $T/128.png $T/256.png electrical.ico
rm -r "$T"
# піктограми вікна (ресурси class path): 32 — з малого гліфа, 64 і 256 — з повної піктограми
R=../../main/resources/app/electrical/app/icons
convert -background none -density 384 electrical-small.svg -resize 32x32 -strip PNG32:$R/electrical-32.png
convert -background none -density 384 electrical.svg -resize 64x64 -strip PNG32:$R/electrical-64.png
convert -background none -density 384 electrical.svg -resize 256x256 -strip PNG32:$R/electrical-256.png
```

Еталонний рендерер — ImageMagick 7 з делегатом rsvg (інші рендерери дають трохи інші пікселі).

Лаунчер запускається з `-XX:MaxRAMPercentage=50` (історія скасування великого щита велика) і `--enable-native-access=javafx.graphics`. PDFBox потребує `sun.misc.Unsafe`, тому образ містить `jdk.unsupported` (`mergedModule` у блоці `jlink`; `:app:run` додає його через `--add-modules`).

## Тип інсталятора хоста

`jpackage` слідує за ОС хоста: Linux — `.deb` (потрібні `dpkg-deb` і `fakeroot`; зібрано й перевірено), Windows — `.msi` (потрібен WiX Toolset; лише налаштовано), macOS — `.dmg` (лише налаштовано; додайте `.icns`, зроблений `iconutil` на Mac).

Встановлена піктограма `.deb` (`/opt/electrical/lib/Electrical.png`) береться з `build/jpackage-resources`, яку наповнює `:app:installerResources`: крок інсталятора jpackage (`--app-image`) ігнорує `--icon`, і типову піктограму Duke перевизначає лише ресурс з назвою інсталятора (`Electrical.png`, у Windows `Electrical.ico`).

## Дистрибутив із Linux-хоста (`:app:dist`)

```bash
./gradlew :app:dist              # усе нижче, плюс .deb, скопійований у app/build/dist, і SHA256SUMS.txt для трьох файлів
./gradlew :app:appImage          # app/build/dist/Electrical-<версія>-x86_64.AppImage
./gradlew :app:windowsInstaller  # app/build/dist/Electrical-Setup-<версія>.exe
./gradlew :app:windowsRuntime    # лише крос-злінковане середовище Windows -> app/build/windows/runtime
./gradlew :app:linuxRuntime      # лише крос-злінковане середовище Linux для AppImage
```

Потрібна **мережа** при першому запуску (завантаження пишуться в `.part`, хешуються, порівнюються із закріпленим SHA-256 і лише тоді переміщуються в `app/build/downloads`; розбіжність видаляє частковий файл) і **запущений демон Docker**. `makensis` та `appimagetool` працюють у одноразових контейнерах невеликого локального образу (`app/src/packaging/docker/Dockerfile`: закріплена база Debian + `nsis` + `file`, збирається один раз задачею `:app:packagingDockerImage`); контейнери без мережі, від імені користувача, бачать проєкт лише для читання й пишуть тільки в `app/build/dist`.

## Офлайн-документація

`:app:offlineDocs` збирає другу копію сайту MkDocs для `file://` у `app/build/offline-docs`: `mkdocs-offline.yml` (успадковує `mkdocs.yml`) вимикає каталожні URL, веб-шрифт і URL сайту, постачає shim `iframe-worker` локально (`app/src/packaging/docs/overrides`; плагін `offline` інакше завантажував би його з unpkg.com), а змінна середовища `OFFLINE=true` вмикає плагін Material `offline` (вбудований індекс пошуку). Збірка для GitHub Pages не змінюється (плагін типово вимкнений). Збірка йде в одноразовому контейнері невеликого локального образу (`app/src/packaging/docs/Dockerfile`: закріплений `python:3.13-slim` + `docs/requirements.txt`, збирається один раз задачею `:app:docsDockerImage`) **без мережі**, від імені користувача, з проєктом лише для читання; потрібен запущений демон Docker, задача **не входить до `check`**.

Результат копіюється в кожен образ середовища як **`docs/`** — програма знаходить його як `java.home/docs`:

| Дистрибутив | Де лежить документація |
|---|---|
| образ `:app:jlink` | `app/build/image/docs` |
| `.deb` (jpackage) | `/opt/electrical/lib/runtime/docs` |
| AppImage | `runtime/docs` усередині AppImage |
| Windows setup | `%LOCALAPPDATA%\Programs\Electrical\runtime\docs` (видаляється разом із середовищем при оновленні та видаленні) |

**Відкриття в Linux.** `Documentation` копіює документацію (з `java.home/docs`, а в розробці — з `electrical.docs.dir`, щоб поведінка була однакова) до `~/Electrical/docs/<версія програми>/` у робочому потоці `Background`, потім відкриває копію: браузери snap/Flatpak не читають `/opt`, а точка монтування AppImage зникає після виходу. Копія пишеться в тимчасову теку поруч із цільовою й атомарно перейменовується; маркер `.copied-from` містить `версія:mtime index.html`, тож нова збірка тієї ж версії копіюється знову; інші теки в `~/Electrical/docs` видаляються. Windows і macOS відкривають встановлені файли напряму (URI через `toASCIIString`).

У скопійованому сайті немає source map і мовних пакетів lunr (індекс пошуку лише англійською). Ліцензії сторонніх компонентів (Material for MkDocs, lunr, escape-html, iframe-worker, іконки Font Awesome) лежать у `legal/third-party`. Офлайн-збірка має дві перевірки: вбудований shim `iframe-worker` звіряється з `docs-iframe-shim-sha256`, а результат сканується так, щоб жоден скрипт, стиль, зображення чи CSS `url()` не вантажилися з мережі й не було компонента «фактів про репозиторій» (перевизначення `partials/source.html`). Образ збірки ставить `app/src/packaging/docs/requirements.lock` (усі транзитивні версії, `pip freeze`; перегенеруйте при зміні `docs/requirements.txt`).

Від `:app:offlineDocs` залежать `:app:jlink`, крос-злінковані середовища, а отже й `:app:jpackage` та `:app:dist`. Для `:app:run` системна властивість `electrical.docs.dir` вказує на `app/build/offline-docs`, якщо ця тека існує (раз запустіть `:app:offlineDocs`); без неї кнопка «Довідка» показує повідомлення «документацію не знайдено» зі шляхом.

## Закріплення (pins)

Усі закріплення — версії бібліотек, контрольні суми jmods Temurin і JavaFX, `appimagetool` і середовище AppImage, дайджест образу документації та базового образу Docker — лежать у `gradle/libs.versions.toml`. Обидва крос-злінковані середовища робить `jlink` хоста з **jmods Eclipse Temurin цільової платформи** та jmods JavaFX від Gluon. **jmods мають бути точно тієї версії, що й JDK хоста** (`temurin-jmods-version`): інакше збірка рано падає з повідомленням. Оновлюючи JDK хоста, оновіть разом `temurin-jmods-version` і два закріплення `temurin-jmods-*-sha256`.

## Windows setup

NSIS (`app/src/packaging/windows/electrical.nsi`): встановлення для поточного користувача (без прав адміністратора) у `%LOCALAPPDATA%\Programs\Electrical`, запис у меню «Пуск», необов'язковий ярлик на робочому столі, деінсталятор у «Програмах», сторінка ліцензій (спершу ліцензія Electrical, потім сторонні повідомлення), інтерфейс українською й англійською, відмова на 32-бітній системі та захист від запущеної програми. Щити користувача в `%APPDATA%\Electrical` ніколи не видаляються. **Інсталятор не підписано** (попередження SmartScreen); підпис потребує сертифіката й не налаштований. Реальну поведінку (встановлення, ярлики, видалення) треба перевіряти на Windows — Linux-хост перевіряє лише структуру результату.

## AppImage

Переносний між дистрибутивами Linux: його середовище зібране з **Linux-jmods** Temurin (вони містять libjpeg, lcms, freetype, harfbuzz), а не з дистрибутивного JDK збирального хоста. `AppRun` — shell-скрипт, що запускає `runtime/bin/java` з аргументами модуля. Вимоги цілі: x86-64, glibc 2.17+, X11/XWayland, GTK 3, FUSE 2 (або `--appimage-extract-and-run`).

## Ліцензії сторонніх бібліотек

`app/src/packaging/legal/third-party/` містить ліцензії та файли NOTICE усього вбудованого (PDFBox, FontBox, Commons Logging, Jackson — Apache-2.0; JavaFX — GPLv2 з Classpath Exception; AtlantaFX — MIT; Ikonli — Apache-2.0; шрифти Noto — SIL OFL); `THIRD-PARTY.txt` перелічує їх із версіями. Задача `jlink` і крос-збірки рантаймів (Windows, Linux) копіюють теку в образ як `legal/` і додають туди `LICENSE.txt` (ліцензія Electrical). **Оновлюйте її, коли додаєте чи оновлюєте залежність.**

Образ середовища містить також `java.net.http` (перевірка оновлень, HTTPS); `crossModules` у `app/build.gradle.kts` перелічує його для крос-злінкованих середовищ, тож перевірка оновлень працює в кожному дистрибутиві.
