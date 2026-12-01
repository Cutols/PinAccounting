module ua.ternopil.pinaccounting.pinaccounting {
    requires javafx.controls;
    requires javafx.fxml;
    requires javafx.web;

    requires org.controlsfx.controls;
    requires org.kordamp.bootstrapfx.core;
    requires eu.hansolo.tilesfx;
    requires com.almasb.fxgl.all;

    opens ua.ternopil.pinaccounting.pinaccounting to javafx.fxml;
    exports ua.ternopil.pinaccounting.pinaccounting;
}