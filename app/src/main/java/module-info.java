module app.electrical.app {
    requires app.electrical.core;
    requires javafx.controls;
    requires atlantafx.base;
    requires org.kordamp.ikonli.javafx;
    requires org.kordamp.ikonli.materialdesign2;
    requires org.apache.pdfbox;
    requires java.net.http;
    requires com.fasterxml.jackson.databind;

    exports app.electrical.app to javafx.graphics;
}
