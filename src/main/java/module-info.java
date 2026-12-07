module ua.ternopil.pinaccounting.pinaccounting {
    requires javafx.controls;
    requires javafx.fxml;
    requires javafx.web;
    requires com.google.gson;
    requires java.net.http;
    requires org.apache.pdfbox;

    requires org.controlsfx.controls;
    requires org.kordamp.bootstrapfx.core;
    requires eu.hansolo.tilesfx;
    requires com.almasb.fxgl.all;

    opens ua.ternopil.pinaccounting.pinaccounting to javafx.fxml;
    opens ua.ternopil.pinaccounting.pinaccounting.controller to javafx.fxml;
    opens ua.ternopil.pinaccounting.pinaccounting.model to com.google.gson;
    opens ua.ternopil.pinaccounting.pinaccounting.service to com.google.gson;
    exports ua.ternopil.pinaccounting.pinaccounting;
    exports ua.ternopil.pinaccounting.pinaccounting.model;
    exports ua.ternopil.pinaccounting.pinaccounting.service;
}
