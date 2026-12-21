package ua.ternopil.pinaccounting.pinaccounting.service;

import ua.ternopil.pinaccounting.pinaccounting.controller.UiFormatters;
import ua.ternopil.pinaccounting.pinaccounting.model.Operation;
import ua.ternopil.pinaccounting.pinaccounting.model.PayrollData;
import ua.ternopil.pinaccounting.pinaccounting.model.Project;
import ua.ternopil.pinaccounting.pinaccounting.model.WorkAssignment;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Aggregates, validates, renames, and safely deletes operation categories across all projects.
 */
public class CategoryService {
    public static final String UNCATEGORIZED_NAME = "Без категорії";
    private static final Locale UKRAINIAN = Locale.forLanguageTag("uk-UA");

    public static String normalize(String categoryName) {
        if (categoryName == null || categoryName.isBlank()) {
            return UNCATEGORIZED_NAME;
        }
        String trimmed = categoryName.trim();
        return UNCATEGORIZED_NAME.equalsIgnoreCase(trimmed) ? UNCATEGORIZED_NAME : trimmed;
    }

    public static boolean isUncategorized(String categoryName) {
        return UNCATEGORIZED_NAME.equalsIgnoreCase(normalize(categoryName));
    }

    public List<CategorySummary> summarizeCategories(PayrollData data, PayrollCalculatorService calculator) {
        Objects.requireNonNull(data, "data");
        Objects.requireNonNull(calculator, "calculator");

        Map<String, CategoryAccumulator> accumulators = new LinkedHashMap<>();
        List<Project> projects = data.getProjects() == null ? List.of() : data.getProjects();

        for (Project project : projects) {
            if (project == null) continue;
            if (project.getCategories() != null) {
                for (String rawCategory : project.getCategories()) {
                    if (rawCategory == null || rawCategory.isBlank()) continue;
                    String trimmed = rawCategory.trim();
                    if (!UNCATEGORIZED_NAME.equalsIgnoreCase(trimmed)) {
                        accumulators.computeIfAbsent(trimmed, CategoryAccumulator::new);
                    }
                }
            }

            if (project.getOperations() == null) continue;
            Set<UUID> projectWorkers = project.getWorkerIds() == null
                    ? Set.of()
                    : project.getWorkerIds().stream().filter(Objects::nonNull).collect(java.util.stream.Collectors.toSet());

            for (Operation operation : project.getOperations()) {
                if (operation == null) continue;
                String category = normalize(operation.getCategoryName());
                CategoryAccumulator acc = accumulators.computeIfAbsent(category, CategoryAccumulator::new);
                ProjectUsageAccumulator usage = acc.projectUsages.computeIfAbsent(project, ProjectUsageAccumulator::new);
                usage.operationCount++;
                acc.operationCount++;

                boolean assigned = false;
                BigDecimal unitPrice = calculator.calculateUnitPrice(operation);
                for (UUID workerId : projectWorkers) {
                    WorkAssignment assignment = project.getAssignment(operation.getId(), workerId);
                    long qty = assignment == null ? 0 : assignment.getQuantity();
                    if (qty > 0) {
                        assigned = true;
                        usage.assignedWorkerIds.add(workerId);
                        acc.affectedWorkerKeys.add(workerId);
                        acc.totalAccrued = acc.totalAccrued.add(unitPrice.multiply(BigDecimal.valueOf(qty)));
                    }
                }
                if (assigned) {
                    usage.assignedOperationCount++;
                    acc.assignedOperationCount++;
                }
            }
        }

        Collator collator = Collator.getInstance(UKRAINIAN);
        collator.setStrength(Collator.TERTIARY);

        Comparator<CategorySummary> comparator = (a, b) -> {
            if (a.system() != b.system()) return a.system() ? 1 : -1;
            return collator.compare(a.name(), b.name());
        };

        return accumulators.values().stream()
                .map(CategoryAccumulator::toSummary)
                .sorted(comparator)
                .toList();
    }

    public String validateRename(PayrollData data, String oldName, String rawNewName) {
        String trimmed = rawNewName == null ? "" : rawNewName.trim();
        if (trimmed.isEmpty()) {
            return "Введіть назву категорії.";
        }
        if (UNCATEGORIZED_NAME.equalsIgnoreCase(trimmed)) {
            return "Назва «" + UNCATEGORIZED_NAME + "» зарезервована системою.";
        }
        for (String existing : allExistingCategoryNames(data)) {
            if (!existing.equals(oldName) && existing.equalsIgnoreCase(trimmed)) {
                return "Категорія з назвою «" + existing + "» вже існує.";
            }
        }
        return null;
    }

    public boolean renameCategory(PayrollData data, String oldName, String newName, StorageService storageService)
            throws IOException {
        Objects.requireNonNull(data, "data");
        Objects.requireNonNull(storageService, "storageService");
        if (isUncategorized(oldName)) {
            throw new IllegalArgumentException("Системну категорію не можна перейменувати.");
        }
        String trimmed = newName == null ? "" : newName.trim();
        String validationError = validateRename(data, oldName, trimmed);
        if (validationError != null) {
            throw new IllegalArgumentException(validationError);
        }
        if (trimmed.equals(oldName)) {
            return false;
        }

        MutationSnapshot snapshot = captureSnapshot(data, oldName);
        try {
            applyRenameInMemory(data, oldName, trimmed);
            storageService.save(data);
            return true;
        } catch (IOException | RuntimeException exception) {
            snapshot.restore();
            throw exception;
        }
    }

    public void deleteCategory(PayrollData data, String categoryName, StorageService storageService)
            throws IOException {
        Objects.requireNonNull(data, "data");
        Objects.requireNonNull(storageService, "storageService");
        if (isUncategorized(categoryName)) {
            throw new IllegalArgumentException("Системну категорію не можна видалити.");
        }

        MutationSnapshot snapshot = captureSnapshot(data, categoryName);
        try {
            applyDeleteInMemory(data, categoryName);
            storageService.save(data);
        } catch (IOException | RuntimeException exception) {
            snapshot.restore();
            throw exception;
        }
    }

    private Set<String> allExistingCategoryNames(PayrollData data) {
        Set<String> names = new LinkedHashSet<>();
        if (data.getProjects() == null) return names;
        for (Project project : data.getProjects()) {
            if (project == null) continue;
            if (project.getCategories() != null) {
                for (String value : project.getCategories()) {
                    if (value != null && !value.isBlank()) names.add(value.trim());
                }
            }
            if (project.getOperations() != null) {
                for (Operation operation : project.getOperations()) {
                    if (operation != null) names.add(normalize(operation.getCategoryName()));
                }
            }
        }
        return names;
    }

    private MutationSnapshot captureSnapshot(PayrollData data, String targetCategory) {
        List<OperationBackup> operationBackups = new ArrayList<>();
        List<ProjectCategoriesBackup> projectBackups = new ArrayList<>();
        if (data.getProjects() != null) {
            for (Project project : data.getProjects()) {
                if (project == null) continue;
                projectBackups.add(new ProjectCategoriesBackup(
                        project,
                        project.getCategories() == null ? null : new ArrayList<>(project.getCategories())));
                if (project.getOperations() != null) {
                    for (Operation operation : project.getOperations()) {
                        if (operation != null && normalize(operation.getCategoryName()).equals(targetCategory)) {
                            operationBackups.add(new OperationBackup(operation, operation.getCategoryName()));
                        }
                    }
                }
            }
        }
        return new MutationSnapshot(operationBackups, projectBackups);
    }

    private void applyRenameInMemory(PayrollData data, String oldName, String newName) {
        if (data.getProjects() == null) return;
        for (Project project : data.getProjects()) {
            if (project == null) continue;
            if (project.getOperations() != null) {
                for (Operation operation : project.getOperations()) {
                    if (operation != null && normalize(operation.getCategoryName()).equals(oldName)) {
                        operation.setCategoryName(newName);
                    }
                }
            }
            if (project.getCategories() != null) {
                List<String> updated = new ArrayList<>();
                for (String category : project.getCategories()) {
                    if (category == null || category.isBlank()) continue;
                    String trimmed = category.trim();
                    String mapped = trimmed.equals(oldName) ? newName : trimmed;
                    if (!updated.contains(mapped)) updated.add(mapped);
                }
                project.setCategories(updated);
            }
        }
    }

    private void applyDeleteInMemory(PayrollData data, String categoryName) {
        if (data.getProjects() == null) return;
        for (Project project : data.getProjects()) {
            if (project == null) continue;
            if (project.getOperations() != null) {
                for (Operation operation : project.getOperations()) {
                    if (operation != null && normalize(operation.getCategoryName()).equals(categoryName)) {
                        operation.setCategoryName(UNCATEGORIZED_NAME);
                    }
                }
            }
            if (project.getCategories() != null) {
                List<String> updated = new ArrayList<>();
                for (String category : project.getCategories()) {
                    if (category == null || category.isBlank()) continue;
                    String trimmed = category.trim();
                    if (!trimmed.equals(categoryName) && !updated.contains(trimmed)) {
                        updated.add(trimmed);
                    }
                }
                project.setCategories(updated);
            }
        }
    }

    private record OperationBackup(Operation operation, String previousCategoryName) {
    }

    private record ProjectCategoriesBackup(Project project, List<String> previousCategories) {
    }

    private record MutationSnapshot(List<OperationBackup> operations, List<ProjectCategoriesBackup> projects) {
        void restore() {
            for (OperationBackup op : operations) {
                op.operation().setCategoryName(op.previousCategoryName());
            }
            for (ProjectCategoriesBackup prj : projects) {
                prj.project().setCategories(prj.previousCategories());
            }
        }
    }

    public record ProjectCategoryUsage(
            Project project,
            int operationCount,
            int assignedOperationCount) {
    }

    public record CategorySummary(
            String name,
            boolean system,
            List<ProjectCategoryUsage> projectUsages,
            int projectCount,
            int operationCount,
            int assignedOperationCount,
            int affectedWorkersCount,
            BigDecimal totalAccrued) {

        public List<String> projectNames() {
            return projectUsages.stream()
                    .map(usage -> usage.project().getName())
                    .filter(Objects::nonNull)
                    .toList();
        }
    }

    private static final class ProjectUsageAccumulator {
        private final Project project;
        private int operationCount;
        private int assignedOperationCount;
        private final Set<UUID> assignedWorkerIds = new LinkedHashSet<>();

        private ProjectUsageAccumulator(Project project) {
            this.project = project;
        }

        private ProjectCategoryUsage toUsage() {
            return new ProjectCategoryUsage(project, operationCount, assignedOperationCount);
        }
    }

    private static final class CategoryAccumulator {
        private final String name;
        private final Map<Project, ProjectUsageAccumulator> projectUsages = new LinkedHashMap<>();
        private final Set<UUID> affectedWorkerKeys = new LinkedHashSet<>();
        private int operationCount;
        private int assignedOperationCount;
        private BigDecimal totalAccrued = BigDecimal.ZERO;

        private CategoryAccumulator(String name) {
            this.name = name;
        }

        private CategorySummary toSummary() {
            List<ProjectCategoryUsage> usages = projectUsages.values().stream()
                    .map(ProjectUsageAccumulator::toUsage)
                    .toList();
            return new CategorySummary(
                    name,
                    UNCATEGORIZED_NAME.equals(name),
                    usages,
                    usages.size(),
                    operationCount,
                    assignedOperationCount,
                    affectedWorkerKeys.size(),
                    totalAccrued.setScale(UiFormatters.MONEY_SCALE, RoundingMode.HALF_UP));
        }
    }
}
