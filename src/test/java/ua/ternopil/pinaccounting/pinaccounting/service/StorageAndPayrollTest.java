package ua.ternopil.pinaccounting.pinaccounting.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.ternopil.pinaccounting.pinaccounting.model.Operation;
import ua.ternopil.pinaccounting.pinaccounting.model.PayrollData;
import ua.ternopil.pinaccounting.pinaccounting.model.Project;
import ua.ternopil.pinaccounting.pinaccounting.model.WorkAssignment;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StorageAndPayrollTest {

    @TempDir
    Path tempDir;

    @Test
    void atomicSaveCreatesBackupAndRemovesTmpFile() throws IOException {
        Path dataFile = tempDir.resolve("data.json");
        StorageService storage = new StorageService(dataFile);

        PayrollData initial = new PayrollData();
        Project p1 = new Project("Перший", "2026-12");
        p1.getOperations().add(new Operation(UUID.randomUUID(), "Оп 1", "Кат", 100, new BigDecimal("0.031")));
        initial.getProjects().add(p1);
        storage.save(initial);

        assertTrue(Files.exists(dataFile));
        assertFalse(Files.exists(tempDir.resolve("data.json.tmp")));
        assertFalse(Files.exists(tempDir.resolve("data.json.bak")));

        String firstSnapshot = Files.readString(dataFile);

        PayrollData updated = new PayrollData();
        Project p2 = new Project("Другий", "2026-12");
        updated.getProjects().add(p2);
        storage.save(updated);

        assertTrue(Files.exists(tempDir.resolve("data.json.bak")));
        assertFalse(Files.exists(tempDir.resolve("data.json.tmp")));
        assertEquals(firstSnapshot, Files.readString(tempDir.resolve("data.json.bak")));
        PayrollData loaded = storage.load();
        assertEquals(1, loaded.getProjects().size());
        assertEquals("Другий", loaded.getProjects().get(0).getName());
    }

    @Test
    void saveFailureCleansUpTmpAndPreservesExistingData() throws IOException {
        Path dataFile = tempDir.resolve("data.json");
        StorageService storage = new StorageService(dataFile);

        PayrollData initial = new PayrollData();
        initial.getProjects().add(new Project("Валідний", "2026-12"));
        storage.save(initial);
        String originalJson = Files.readString(dataFile);

        // Simulate failure during serialization via a cyclic/unserializable custom object isn't needed:
        // verify non-existent parent file target where dataFile itself is a directory triggers IOException safely
        Path dirAsFile = tempDir.resolve("blocked-dir");
        Files.createDirectory(dirAsFile);
        StorageService failingStorage = new StorageService(dirAsFile);

        assertThrows(IOException.class, () -> failingStorage.save(initial));
        assertFalse(Files.exists(tempDir.resolve("blocked-dir.tmp")));
        assertEquals(originalJson, Files.readString(dataFile));
    }

    @Test
    void calculatorPreservesThirdDecimalPrecision() {
        PayrollCalculatorService calculator = new PayrollCalculatorService();
        Operation op = new Operation(UUID.randomUUID(), "Стачування", "Основні", 35, new BigDecimal("0.031"));

        BigDecimal unitPrice = calculator.calculateUnitPrice(op);
        assertEquals(new BigDecimal("1.085"), unitPrice);

        Project project = new Project("Тест", "2026-12");
        UUID workerId = UUID.randomUUID();
        project.getWorkerIds().add(workerId);
        project.getOperations().add(op);
        project.putAssignment(new WorkAssignment(op.getId(), workerId, 10));

        assertEquals(new BigDecimal("10.850"), calculator.calculateRowWorkerPay(project, op, workerId));
        assertEquals(new BigDecimal("10.850"), calculator.calculateTotalWorkerPay(project, workerId));
    }
}
