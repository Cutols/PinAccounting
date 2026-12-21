package ua.ternopil.pinaccounting.pinaccounting.service;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import ua.ternopil.pinaccounting.pinaccounting.model.PayrollData;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public class StorageService {
    private static final double DEFAULT_ZOOM_SCALE = 1.0;
    private static final double MIN_ZOOM_SCALE = 0.60;
    private static final double MAX_ZOOM_SCALE = 1.30;

    private final Path dataFile;
    private final Path settingsFile;
    private final Gson gson;

    public StorageService() {
        this(Path.of(System.getProperty("user.home"), ".sewing-payroll", "data.json"));
    }

    public StorageService(Path dataFile) {
        this.dataFile = dataFile.toAbsolutePath().normalize();
        this.settingsFile = this.dataFile.resolveSibling("settings.json");
        this.gson = new GsonBuilder().setPrettyPrinting().create();
    }

    public double loadZoomScale() throws IOException {
        if (Files.notExists(settingsFile)) return DEFAULT_ZOOM_SCALE;
        try (Reader reader = Files.newBufferedReader(settingsFile, StandardCharsets.UTF_8)) {
            UiSettings settings = gson.fromJson(reader, UiSettings.class);
            if (settings == null || !Double.isFinite(settings.zoomScale)) return DEFAULT_ZOOM_SCALE;
            return clampZoomScale(settings.zoomScale);
        }
    }

    public void saveZoomScale(double zoomScale) throws IOException {
        UiSettings settings = new UiSettings();
        settings.zoomScale = clampZoomScale(zoomScale);

        Path parent = settingsFile.getParent();
        Files.createDirectories(parent);
        Path temporaryFile = Files.createTempFile(parent, "settings-", ".json.tmp");
        boolean moved = false;
        try {
            try (Writer writer = Files.newBufferedWriter(temporaryFile, StandardCharsets.UTF_8)) {
                gson.toJson(settings, writer);
            }
            try {
                Files.move(temporaryFile, settingsFile,
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporaryFile, settingsFile, StandardCopyOption.REPLACE_EXISTING);
            }
            moved = true;
        } finally {
            if (!moved) Files.deleteIfExists(temporaryFile);
        }
    }

    public PayrollData load() throws IOException {
        if (Files.notExists(dataFile)) {
            PayrollData emptyData = new PayrollData();
            save(emptyData);
            return emptyData;
        }

        try (Reader reader = Files.newBufferedReader(dataFile, StandardCharsets.UTF_8)) {
            PayrollData data = gson.fromJson(reader, PayrollData.class);
            return data == null ? new PayrollData() : data;
        }
    }

    public void save(PayrollData data) throws IOException {
        Path parent = dataFile.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path temporaryFile = dataFile.resolveSibling(dataFile.getFileName() + ".tmp");
        Path backupFile = dataFile.resolveSibling(dataFile.getFileName() + ".bak");
        boolean moved = false;
        try {
            try (BufferedWriter writer = Files.newBufferedWriter(temporaryFile, StandardCharsets.UTF_8)) {
                gson.toJson(data, writer);
                writer.flush();
            }
            if (Files.exists(dataFile) && Files.isRegularFile(dataFile)) {
                Files.copy(dataFile, backupFile, StandardCopyOption.REPLACE_EXISTING);
            }
            try {
                Files.move(temporaryFile, dataFile,
                        StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporaryFile, dataFile, StandardCopyOption.REPLACE_EXISTING);
            }
            moved = true;
        } finally {
            if (!moved) {
                Files.deleteIfExists(temporaryFile);
            }
        }
    }

    public Path getDataFile() {
        return dataFile;
    }

    public Path getSettingsFile() {
        return settingsFile;
    }

    private double clampZoomScale(double zoomScale) {
        if (!Double.isFinite(zoomScale)) return DEFAULT_ZOOM_SCALE;
        return Math.max(MIN_ZOOM_SCALE, Math.min(MAX_ZOOM_SCALE, zoomScale));
    }

    private static class UiSettings {
        private double zoomScale = DEFAULT_ZOOM_SCALE;
    }
}
