package ua.ternopil.pinaccounting.pinaccounting.service;

import ua.ternopil.pinaccounting.pinaccounting.model.Operation;
import ua.ternopil.pinaccounting.pinaccounting.model.Project;
import ua.ternopil.pinaccounting.pinaccounting.model.WorkAssignment;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.Objects;
import java.util.UUID;

public class PayrollCalculatorService {
    private static final int MONEY_SCALE = 2;
    private static final RoundingMode ROUNDING_MODE = RoundingMode.HALF_UP;

    public BigDecimal calculateUnitPrice(Operation operation) {
        Objects.requireNonNull(operation, "operation");
        return BigDecimal.valueOf(operation.getTimeSeconds())
                .multiply(Objects.requireNonNull(operation.getRatePerSecond(), "ratePerSecond"))
                .setScale(MONEY_SCALE, ROUNDING_MODE);
    }

    public long calculateTotalOperationQty(Project project, UUID operationId) {
        Objects.requireNonNull(project, "project");
        return project.getAssignments().values().stream()
                .filter(Objects::nonNull)
                .filter(assignment -> Objects.equals(operationId, assignment.getOperationId()))
                .filter(assignment -> project.getWorkerIds().contains(assignment.getWorkerId()))
                .mapToLong(WorkAssignment::getQuantity)
                .sum();
    }

    public BigDecimal calculateRowWorkerPay(Project project, Operation operation, UUID workerId) {
        Objects.requireNonNull(project, "project");
        Objects.requireNonNull(operation, "operation");
        if (!project.getWorkerIds().contains(workerId)) {
            return zeroMoney();
        }
        long quantity = quantityFor(project, operation.getId(), workerId);
        return calculateUnitPrice(operation)
                .multiply(BigDecimal.valueOf(quantity))
                .setScale(MONEY_SCALE, ROUNDING_MODE);
    }

    public BigDecimal calculateTotalWorkerPay(Project project, UUID workerId) {
        Objects.requireNonNull(project, "project");
        Objects.requireNonNull(workerId, "workerId");
        if (!project.getWorkerIds().contains(workerId)) {
            return zeroMoney();
        }

        BigDecimal total = project.getOperations().stream()
                .filter(Objects::nonNull)
                .map(operation -> calculateUnitPrice(operation)
                        .multiply(BigDecimal.valueOf(quantityFor(project, operation.getId(), workerId))))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return total.setScale(MONEY_SCALE, ROUNDING_MODE);
    }

    public BigDecimal calculateTotalProjectPay(Project project) {
        Objects.requireNonNull(project, "project");
        return project.getWorkerIds().stream()
                .filter(Objects::nonNull)
                .distinct()
                .map(workerId -> calculateTotalWorkerPay(project, workerId))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(MONEY_SCALE, ROUNDING_MODE);
    }

    public WorkerStatistics calculateWorkerStatistics(UUID workerId, Collection<Project> projects) {
        Objects.requireNonNull(workerId, "workerId");
        Objects.requireNonNull(projects, "projects");

        int projectCount = 0;
        BigDecimal totalAccrued = BigDecimal.ZERO;
        for (Project project : projects) {
            if (project != null && project.getWorkerIds().contains(workerId)) {
                projectCount++;
                totalAccrued = totalAccrued.add(calculateTotalWorkerPay(project, workerId));
            }
        }
        return new WorkerStatistics(projectCount, totalAccrued.setScale(MONEY_SCALE, ROUNDING_MODE));
    }

    private long quantityFor(Project project, UUID operationId, UUID workerId) {
        WorkAssignment assignment = project.getAssignment(operationId, workerId);
        return assignment == null ? 0 : assignment.getQuantity();
    }

    private BigDecimal zeroMoney() {
        return BigDecimal.ZERO.setScale(MONEY_SCALE, ROUNDING_MODE);
    }

    public record WorkerStatistics(int projectCount, BigDecimal totalAccrued) {
    }
}
