# Збирання, запуск, тести

## Вимоги

- **JDK 25** на машині розробника (лише для розробки). Gradle Wrapper сам завантажує Gradle — ніколи не встановлюйте Gradle окремо, завжди користуйтеся `./gradlew`.
- Дисплей для `:app:run`.

## Команди

Із кореня репозиторію:

```bash
./gradlew build                          # компіляція + усі тести + перевірки
./gradlew :core:test --tests '<Клас>'    # цільові тести під час розробки
./gradlew check                          # повна перевірка (перед комітом)
./gradlew :app:run                       # запустити застосунок
./gradlew :app:screenshots               # перегенерувати знімки екрана для документації
```

Щоб запустити програму з іншою текою даних:

```bash
JAVA_TOOL_OPTIONS=-Delectrical.data.dir=/tmp/electrical ./gradlew :app:run
```

## Версії

Усі версії (бібліотеки, плагіни та закріплення для пакування) лежать лише в `gradle/libs.versions.toml`. Toolchain — Java 25. Бібліотеки, вбудовані в програму: JavaFX, AtlantaFX, Ikonli, Jackson, Apache PDFBox (з вбудованими шрифтами Noto).

## Тести

JUnit 5 + AssertJ.

- `core`: правила предметної області з успішними й помилковими випадками, цикл «модель → JSON → модель» і суворість формату, сховище, геометрія та **спільні випадки коротких замикань**. Тести читають фікстури з `../shared/fixtures` (системна властивість `electrical.fixtures.dir`, задана для `:core:test`) через **суто тестовий** адаптер, що перетворює JSON `content` вебверсії на модель Java. Фікстури для цього репозиторію лише для читання: в окремому клоні без цієї теки два тестові класи на фікстурах (`SharedCasesTest`, `ViolationContractTest`) не можуть виконатися.
- `app`: безголові димові тести інтерфейсу на TestFX + Monocle (програмний конвеєр `prism.order=sw`, дисплей не потрібен) і тест жестів полотна.

Під час розробки запускайте лише тести, пов'язані зі зміною; `./gradlew check` — один раз перед комітом.

## Знімки екрана для документації

`./gradlew :app:screenshots` запускає генератор (`app/src/test/java/app/electrical/app/editor/Screenshots*.java`): справжня програма, безголово, фіксоване вікно 1440 × 900, **тимчасова тека даних** (ніколи не справжня) з демонстраційним щитом, побудованим програмно (`DemoPanel`). Він записує `docs/images/{uk,en}/*.png` (PNG із палітрою, кожен значно менший за 300 КБ). Генератор позначено тегом `screenshots`: його виключено з `test`, а отже й з `check`. Запускайте його після помітної зміни інтерфейсу й комітьте змінені зображення.

## Сайт документації

Сайт — MkDocs Material із `mkdocs-static-i18n` (`docs/uk/…` — мова-еталон, `docs/en/…` — переклад; однакові назви файлів в обох). Зібрати його без встановлення чогось на хост:

```bash
docker run --rm -v "$PWD":/work -w /work python:3.13-slim sh -c \
  "pip install -r docs/requirements.txt && mkdocs build --strict --site-dir /tmp/site"
```

`strict` перетворює попередження (биті посилання, відсутні зображення) на помилки. Після пушу в `main`, що зачіпає `docs/**`, `mkdocs.yml` або workflow, GitHub Actions збирає сайт із закріпленими версіями з `docs/requirements.txt` і публікує його на GitHub Pages (`actions/upload-pages-artifact` + `actions/deploy-pages`). У налаштуваннях репозиторію для Pages має бути джерело «GitHub Actions».
