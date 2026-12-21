package ua.ternopil.pinaccounting.pinaccounting.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.ternopil.pinaccounting.pinaccounting.model.*;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CategoryServiceTest {
    @TempDir Path directory;
    private final CategoryService categories = new CategoryService();
    private final PayrollCalculatorService payroll = new PayrollCalculatorService();

    private PayrollData sample() {
        PayrollData data = new PayrollData();
        UUID worker = UUID.randomUUID();
        for (int i = 0; i < 2; i++) {
            Project project = new Project("Проєкт " + i, "");
            project.getWorkerIds().add(worker);
            project.getCategories().add("Основна");
            project.getCategories().add("Друга");
            for (String name : new String[]{"Основна", "Друга", CategoryService.UNCATEGORIZED_NAME}) {
                Operation op = new Operation(UUID.randomUUID(), "Шов", name, 35, new BigDecimal("0.031"));
                project.getOperations().add(op);
                project.putAssignment(new WorkAssignment(op.getId(), worker, 10));
            }
            data.getProjects().add(project);
        }
        return data;
    }

    @Test void deletionPreservesOperationsAssignmentsAndPayrollAcrossProjects() throws Exception {
        PayrollData data = sample();
        StorageService storage = new StorageService(directory.resolve("data.json"));
        storage.save(data);
        var before = data.getProjects().stream().map(payroll::calculateTotalProjectPay).toList();
        var ids = data.getProjects().stream().flatMap(p -> p.getOperations().stream()).map(Operation::getId).toList();
        var assignments = data.getProjects().stream().map(p -> new java.util.LinkedHashMap<>(p.getAssignments())).toList();
        var summary = categories.summarizeCategories(data, payroll).stream()
                .filter(c -> c.name().equals("Основна")).findFirst().orElseThrow();
        assertEquals(2, summary.projectCount());
        assertEquals(2, summary.assignedOperationCount());
        assertEquals(1, summary.affectedWorkersCount());
        categories.deleteCategory(data, "Основна", storage);
        categories.deleteCategory(data, "Друга", storage);
        assertEquals(before, data.getProjects().stream().map(payroll::calculateTotalProjectPay).toList());
        assertEquals(ids, data.getProjects().stream().flatMap(p -> p.getOperations().stream()).map(Operation::getId).toList());
        assertEquals(assignments, data.getProjects().stream().map(Project::getAssignments).toList());
        var summaries = categories.summarizeCategories(storage.load(), payroll);
        assertEquals(1, summaries.size());
        assertEquals(CategoryService.UNCATEGORIZED_NAME, summaries.get(0).name());
        assertEquals(6, summaries.get(0).operationCount());
    }

    @Test void renameValidatesAndUpdatesAllProjects() throws Exception {
        PayrollData data = sample();
        StorageService storage = new StorageService(directory.resolve("data.json"));
        assertNotNull(categories.validateRename(data, "Основна", " друга "));
        assertNotNull(categories.validateRename(data, "Основна", "Без категорії"));
        assertNotNull(categories.validateRename(data, "Основна", "  "));
        assertThrows(IllegalArgumentException.class, () -> categories.deleteCategory(data, "Без категорії", storage));
        var before = data.getProjects().stream().map(payroll::calculateTotalProjectPay).toList();
        assertTrue(categories.renameCategory(data, "Основна", " Нова ", storage));
        for (Project project : storage.load().getProjects()) {
            assertEquals("Нова", project.getOperations().get(0).getCategoryName());
            assertTrue(project.getCategories().contains("Нова"));
        }
        assertEquals(before, data.getProjects().stream().map(payroll::calculateTotalProjectPay).toList());
    }

    @Test void failedSaveRestoresNamesAndRegistries() {
        PayrollData data = sample();
        StorageService failing = new StorageService(directory.resolve("data.json")) {
            @Override public void save(PayrollData ignored) throws IOException { throw new IOException("test failure"); }
        };
        assertThrows(IOException.class, () -> categories.deleteCategory(data, "Основна", failing));
        assertThrows(IOException.class, () -> categories.renameCategory(data, "Основна", "Нова", failing));
        for (Project project : data.getProjects()) {
            assertEquals("Основна", project.getOperations().get(0).getCategoryName());
            assertEquals(java.util.List.of("Основна", "Друга"), project.getCategories());
        }
    }

    @Test void legacyNullAndBlankCategoriesLoadAndSave() throws Exception {
        Path file = directory.resolve("data.json");
        Files.writeString(file, "{\"projects\":[{\"name\":\"Старий\",\"operations\":["
                + "{\"categoryName\":null,\"timeSeconds\":1,\"ratePerSecond\":0.031},"
                + "{\"categoryName\":\"  \",\"timeSeconds\":2,\"ratePerSecond\":0.031}]}]}");
        StorageService storage = new StorageService(file);
        PayrollData data = storage.load();
        var summaries = categories.summarizeCategories(data, payroll);
        assertEquals(1, summaries.size());
        assertTrue(summaries.get(0).system());
        assertEquals(2, summaries.get(0).operationCount());
        storage.save(data);
        assertEquals(2, storage.load().getProjects().get(0).getOperations().size());
    }
}
