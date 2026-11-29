module app.electrical.core {
    requires com.fasterxml.jackson.databind;

    exports app.electrical.core.model;
    exports app.electrical.core.geometry;
    exports app.electrical.core.editor;
    exports app.electrical.core.validation;
    exports app.electrical.core.shortcircuit;
    exports app.electrical.core.format;
    exports app.electrical.core.pdf;
    exports app.electrical.core.storage;
    exports app.electrical.core.summary;
}
