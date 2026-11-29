# Формат файлів

Щит — це один JSON-файл у UTF-8 з назвою `<id щита>.json`. Основний опис — Javadoc класу `PanelCodec` (`core/.../format`); ця сторінка — стислий виклад.

```json
{
  "formatVersion": 1,
  "id": "1dc00bce-3222-460f-b511-7ebcea686e32",
  "name": "Apartment: main panel",
  "createdAt": "2026-11-26T20:15:00Z",
  "updatedAt": "2026-11-29T18:42:00Z",
  "content": {
    "railWidthModules": 20,
    "inputCableSide": "top",
    "outputCableSide": "bottom",
    "inputCables": [
      { "id": "…", "label": "Mains", "voltageTenths": 2300, "frequencyHundredths": 5000,
        "crossSectionHundredths": 400, "wires": [ { "id": "…", "colour": "brown" } ] }
    ],
    "outputCables": [
      { "id": "…", "label": "XS1", "description": "Kitchen sockets", "load": "socket", "wires": [ … ] }
    ],
    "terminalRow": [],
    "bottomTerminalRow": [
      { "id": "…", "offsetModules": 4, "widthModules": 3, "terminalCount": 6, "colour": "blue", "label": "N" }
    ],
    "rails": [
      { "id": "…", "spacingTenths": 1300,
        "elements": [
          { "kind": "device", "id": "…", "offsetModules": 0, "widthModules": 1, "label": "C16",
            "marking": "QF1", "sidesSwapped": false, "style": "breaker", "on": true,
            "poles": [ { "transit": false } ] }
        ],
        "terminalBlocks": [ { "id": "…", "offsetModules": 14, "widthModules": 1, "terminalCount": 4,
                              "colour": "green-yellow", "label": "PE" } ],
        "busbars": [ { "id": "…", "type": "LN", "colour": null, "firstElementId": "…", "count": 4 } ] }
    ],
    "wires": [
      { "id": "…", "colour": "brown", "crossSection": "4",
        "start": { "kind": "cableWire", "cableWireId": "…" },
        "end": { "kind": "pole", "elementId": "…", "poleIndex": 0, "side": "input" },
        "bends": [ { "x": 100, "y": 1100 }, { "x": 244, "y": 1100 } ] }
    ]
  }
}
```

## Поля

- **Верхній рівень:** `formatVersion` (ціле), `id` (UUID, збігається з назвою файла), `name`, `createdAt`, `updatedAt` і — лише для щита в кошику — `trashedAt` (UTC ISO-8601, цілі секунди), `content`.
- **Вміст:** `railWidthModules`, `inputCableSide`, `outputCableSide` (`top`/`bottom`/`left`/`right`), `inputCables`, `outputCables`, `terminalRow`, `bottomTerminalRow`, `rails`, `wires`. Поля `layoutVersion` немає: існує лише поточний макет креслення.
- **Рейки** містять `elements` (`kind` — `device`, `ats` або `accessory`), `terminalBlocks` і `busbars`. Апарат має `style`, `on` та `poles` (`transit` на полюс); АВР — `state` (`A`/`B`/`off`) і `phases`; аксесуар — `accessoryType` і `phases` (`null` для розетки).
- **Кінці проводів** мають `kind`: `pole` (`elementId`, `poleIndex`, `side` = `input`/`output`/`coil`), `terminal` (`terminalBlockId`, `terminalIndex`, `contactSide`), `cableWire` (`cableWireId`), `busbar` (`busbarId`, `feedIndex`).
- **Кольори:** `black`, `brown`, `red`, `blue`, `grey`, `green-yellow`; клемні блоки й шини допускають також `null` (типовий сірий).

## Одиниці: жодного шуму плаваючої коми

У файлі **немає чисел із плаваючою комою**. Довжини (координати зламів, відстань між рейками) — цілі **десяті частки міліметра**; напруга кабелю — цілі **десяті частки вольта** (`2300` = 230,0 В); частота й переріз — цілі **соті частки** (`5000` = 50 Гц, `400` = 4 мм²). Переріз проводу щита — код із ряду `1`, `1.5`, `2.5`, `4`, `6`. Перетворення на десяткові числа й назад — лише на межі кодека та інтерфейсу. Десяткові дроби, експоненти, нескінченні й позадіапазонні числа під час читання відхиляються.

## Ідентифікатори

Ідентифікатори — UUID RFC 4122 у нижньому регістрі, унікальні в межах щита (включно з проводами кабелів, блоками й шинами). Клемні блоки адресуються за id на весь щит. `id` щита стабільний: сховище працює за ним, назва — унікальний атрибут і ніколи не ім'я файла.

## Суворість

Читання перевіряє **структуру**: типи, обов'язкові поля, **відсутність невідомих властивостей**, відомі значення перелічень; дубльовані ключі й зайві токени відхиляються, непарні сурогати в рядках заборонені. Правила предметної області перевіряє окремо `PanelValidator`. Файл, що не пройшов перевірку, можна відкрити (він показує порушення), але не можна зберегти.

## Правило версіонування

Поточна `formatVersion` — **1**.

- **Кожна зміна формату** (поле додано, видалено, перейменовано, змінено масштаб чи зміст) **піднімає `formatVersion`**: читач відхиляє невідомі властивості, тож новий файл не можна помилково прочитати старою збіркою, а старий — новою.
- Відсутня, некоректна або старіша версія — «непідтримувана версія»; **більша** — окрема помилка «створено новішою версією». Нічого не завантажується «навмання».
- Старіші версії проходитимуть через єдиний хук міграції, коли з'явиться версія 2.

## Метадані, кошик і обмін

Стан кошика зберігається у файлі щита (`trashedAt`); файли ніколи не переміщуються. Експорт записує щит як активний (позначку кошика знято). Файли **не** обмінюються з вебверсією.
