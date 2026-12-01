package ua.ternopil.pinaccounting.pinaccounting.service;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import ua.ternopil.pinaccounting.pinaccounting.model.PayrollData;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public class StorageService {
    private final Path dataFile;
    private final Gson gson;

    public StorageService() {
        this(Path.of(System.getProperty("user.home"), ".sewing-payroll", "data.json"));
    }

    public StorageService(Path dataFile) {
        this.dataFile = dataFile.toAbsolutePath().normalize();
        this.gson = new GsonBuilder().setPrettyPrinting().create();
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
        Files.createDirectories(parent);
        Path temporaryFile = Files.createTempFile(parent, "data-", ".json.tmp");
        boolean moved = false;
        try {
            try (Writer writer = Files.newBufferedWriter(temporaryFile, StandardCharsets.UTF_8)) {
                gson.toJson(data, writer);
            }
            try {
                Files.move(temporaryFile, dataFile,
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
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
}
