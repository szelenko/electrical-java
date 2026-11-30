package app.electrical.core.summary;

import java.util.Map;

/**
 * A {@link Translate} with the Ukrainian texts of {@code frontend/src/locales/uk.json} that the summary uses (plural
 * forms are replaced by the single text of that key's first variant). An unknown key is returned as the key itself, so a
 * missing text shows up in an assertion.
 */
public final class UkTexts implements Translate {

    public static final UkTexts UK = new UkTexts(false);
    /** English with decimal point, used to contrast number formatting. */
    public static final UkTexts EN = new UkTexts(true);

    private static final Map<String, String> UK_TEXTS = Map.ofEntries(
            Map.entry("common.none", "немає"),
            Map.entry("panels.summary.placement", "Розташування: {side}"),
            Map.entry("panels.summary.inputCables", "Вхідні кабелі"),
            Map.entry("panels.summary.outputCables", "Вихідні кабелі"),
            Map.entry("panels.summary.cable", "Кабель {n}"),
            Map.entry("panels.summary.cableLabelled", "Кабель {n} «{label}»"),
            Map.entry("panels.summary.wire", "Провід {n}: {colour}"),
            Map.entry("panels.summary.defaultBlock", "Клемник"),
            Map.entry("panels.summary.rowBlock", "{name}: {width} мод., клем: {count}, колір: {colour}"),
            Map.entry("panels.summary.railBlock", "{width} мод., клем: {count}, колір: {colour}"),
            Map.entry("panels.summary.railBlockLabelled", "{label}: {width} мод., клем: {count}, колір: {colour}"),
            Map.entry("panels.summary.rails", "DIN-рейки"),
            Map.entry("panels.summary.railWidth", "Ширина рейок: {n} мод."),
            Map.entry("panels.summary.rail", "Рейка {n}: відступ {spacing} мм"),
            Map.entry("panels.summary.devices", "Апарати"),
            Map.entry("panels.summary.busbars", "Шини"),
            Map.entry("panels.summary.busbar", "Шина {type}: апаратів {n}, колір: {colour}"),
            Map.entry("panels.summary.terminalBlocks", "Клемні блоки"),
            Map.entry("panels.summary.wires", "Проводи щита"),
            Map.entry("panels.summary.wireCount", "Проводів: {n}"),
            Map.entry("panels.summary.shortCircuits", "Короткі замикання"),
            Map.entry("panels.summary.noShortCircuits", "КЗ не виявлено"),
            Map.entry("panels.summary.foundShortCircuits", "Виявлено КЗ: {n}"),
            Map.entry("panels.summary.group", "Група {n}: джерела — {sources}; проводи — {wires}"),
            Map.entry("panels.summary.noWires", "немає"),
            Map.entry("domain.colour.black", "чорний"),
            Map.entry("domain.colour.brown", "коричневий"),
            Map.entry("domain.colour.red", "червоний"),
            Map.entry("domain.colour.blue", "синій"),
            Map.entry("domain.colour.green-yellow", "жовто-зелений"),
            Map.entry("domain.colour.grey", "сірий"),
            Map.entry("domain.colour.default", "сірий (типовий)"),
            Map.entry("domain.cableSide.top", "зверху"),
            Map.entry("domain.cableSide.bottom", "знизу"),
            Map.entry("domain.cableSide.left", "зліва"),
            Map.entry("domain.cableSide.right", "справа"),
            Map.entry("domain.contactSide.top", "зверху"),
            Map.entry("domain.contactSide.bottom", "знизу"),
            Map.entry("domain.contactSide.left", "ліворуч"),
            Map.entry("domain.contactSide.right", "праворуч"),
            Map.entry("domain.side.input", "вхід"),
            Map.entry("domain.side.output", "вихід"),
            Map.entry("domain.rowTitle.top", "Верхній ряд клемників"),
            Map.entry("domain.rowTitle.bottom", "Нижній ряд клемників"),
            Map.entry("domain.rowIn.top", "верхньому"),
            Map.entry("domain.rowIn.bottom", "нижньому"),
            Map.entry("domain.deviceStyle.breaker", "Автомат"),
            Map.entry("domain.deviceStyle.rcd", "ПЗВ"),
            Map.entry("domain.deviceStyle.voltageRelay", "Реле напруги"),
            Map.entry("domain.deviceStyle.rcbo", "АВДТ"),
            Map.entry("domain.deviceStyle.switch", "Рубильник"),
            Map.entry("domain.deviceStyle.contactor", "Контактор"),
            Map.entry("domain.deviceStyle.impulseRelay", "Імпульсне реле"),
            Map.entry("domain.ats.name", "АВР"),
            Map.entry("domain.ats.sourceA", "А"),
            Map.entry("domain.ats.sourceB", "Б"),
            Map.entry("domain.ats.state.A", "А"),
            Map.entry("domain.ats.state.B", "Б"),
            Map.entry("domain.ats.state.off", "0"),
            Map.entry("domain.units.rating", "{v} В / {f} Гц / {s} мм²"),
            Map.entry("domain.ordinal", "№{n}"),
            Map.entry("domain.element.modules", "{n} мод."),
            Map.entry("domain.element.poles", "полюсів: {n}"),
            Map.entry("domain.element.on", "увімкнено"),
            Map.entry("domain.element.off", "вимкнено"),
            Map.entry("domain.element.transit", "транзитні полюси: {list}"),
            Map.entry("domain.element.atsSummary", "{title}, {width} мод., стан: {state}"),
            Map.entry("domain.element.phases", "фаз: {n}"),
            Map.entry("domain.panelWire.short", "провід №{n}"),
            Map.entry("domain.panelWire.full", "№{n} {colour}, {crossSection} мм², {from} → {to}"),
            Map.entry("domain.cableWire.input", "вхідний кабель {cable}, провід {wire} ({colour})"),
            Map.entry("domain.cableWire.output", "вихідний кабель {cable}, провід {wire} ({colour})"),
            Map.entry("domain.endpoint.device", "апарат {name}, полюс {pole} ({side})"),
            Map.entry("domain.endpoint.atsInput", "АВР {name}, вхід {source} {line}"),
            Map.entry("domain.endpoint.atsOutput", "АВР {name}, вихід {line}"),
            Map.entry("domain.endpoint.busbar", "шина {type} №{n}, вивід {feed}"),
            Map.entry("domain.endpoint.rowBlock", "клемник у {row} ряду {name}, клема {terminal} ({side})"),
            Map.entry("domain.endpoint.railBlock", "клемний блок {name}, клема {terminal} ({side})"),
            Map.entry("domain.endpoint.accessory", "{kind} {name}, вивід {role}"),
            Map.entry("domain.endpoint.coil", "котушка {name}, {terminal}"),
            Map.entry("domain.accessory.type.spd", "ПЗІП"),
            Map.entry("domain.accessory.type.socket", "Розетка"),
            Map.entry("domain.accessory.type.lamp", "Сигнальна лампа"));

    private final boolean english;

    private UkTexts(boolean english) {
        this.english = english;
    }

    @Override
    public String get(String key, Object... namedArgs) {
        String text = UK_TEXTS.getOrDefault(key, key);
        for (int i = 0; i + 1 < namedArgs.length; i += 2) {
            Object value = namedArgs[i + 1];
            text = text.replace("{" + namedArgs[i] + "}", plain(value, english));
        }
        return text;
    }

    /** Numbers like the app's formatter: plain digits, Ukrainian writes the decimal separator as a comma. */
    private static String plain(Object value, boolean english) {
        if (value instanceof java.math.BigDecimal number) {
            String text = number.toPlainString();
            return english ? text : text.replace('.', ',');
        }
        return String.valueOf(value);
    }
}
