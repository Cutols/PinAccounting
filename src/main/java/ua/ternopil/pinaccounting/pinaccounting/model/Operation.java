package ua.ternopil.pinaccounting.pinaccounting.model;

import java.math.BigDecimal;
import java.util.UUID;

public class Operation {
    private UUID id = UUID.randomUUID();
    private String name = "";
    private String categoryName = "";
    private int timeSeconds;
    private BigDecimal ratePerSecond = new BigDecimal("0.02");

    public Operation() {
    }

    public Operation(String name, String categoryName, int timeSeconds) {
        this(UUID.randomUUID(), name, categoryName, timeSeconds, new BigDecimal("0.02"));
    }

    public Operation(UUID id, String name, String categoryName, int timeSeconds, BigDecimal ratePerSecond) {
        this.id = id == null ? UUID.randomUUID() : id;
        this.name = name;
        this.categoryName = categoryName;
        this.timeSeconds = timeSeconds;
        this.ratePerSecond = ratePerSecond == null ? new BigDecimal("0.02") : ratePerSecond;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getCategoryName() {
        return categoryName;
    }

    public void setCategoryName(String categoryName) {
        this.categoryName = categoryName;
    }

    public int getTimeSeconds() {
        return timeSeconds;
    }

    public void setTimeSeconds(int timeSeconds) {
        this.timeSeconds = timeSeconds;
    }

    public BigDecimal getRatePerSecond() {
        return ratePerSecond;
    }

    public void setRatePerSecond(BigDecimal ratePerSecond) {
        this.ratePerSecond = ratePerSecond;
    }
}
