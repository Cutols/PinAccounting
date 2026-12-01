package ua.ternopil.pinaccounting.pinaccounting.model;

import java.util.UUID;

public class Worker {
    private UUID id = UUID.randomUUID();
    private String fullName = "";
    private String position = "";
    private String accentColor = "#7B16F5";

    public Worker() {
    }

    public Worker(String fullName, String position) {
        this(UUID.randomUUID(), fullName, position);
    }

    public Worker(UUID id, String fullName, String position) {
        this.id = id == null ? UUID.randomUUID() : id;
        this.fullName = fullName;
        this.position = position;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getPosition() {
        return position;
    }

    public void setPosition(String position) {
        this.position = position;
    }

    public String getAccentColor() {
        return accentColor;
    }

    public void setAccentColor(String accentColor) {
        this.accentColor = accentColor;
    }
}
