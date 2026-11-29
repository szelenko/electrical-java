module app.electrical.app {
    requires app.electrical.core;
    requires javafx.controls;
    requires atlantafx.base;
    requires org.kordamp.ikonli.javafx;
    requires org.kordamp.ikonli.materialdesign2;
    requires org.apache.pdfbox;

    exports app.electrical.app to javafx.graphics;
}
