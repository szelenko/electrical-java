module app.electrical.app {
    requires app.electrical.core;
    requires javafx.controls;
    requires atlantafx.base;
    requires org.kordamp.ikonli.javafx;
    requires org.kordamp.ikonli.materialdesign2;

    exports app.electrical.app to javafx.graphics;
}
