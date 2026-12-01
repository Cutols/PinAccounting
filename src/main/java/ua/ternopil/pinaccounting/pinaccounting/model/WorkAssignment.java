package ua.ternopil.pinaccounting.pinaccounting.model;

import java.util.UUID;

public class WorkAssignment {
    private UUID operationId;
    private UUID workerId;
    private long quantity;

    public WorkAssignment() {
    }

    public WorkAssignment(UUID operationId, UUID workerId, long quantity) {
        this.operationId = operationId;
        this.workerId = workerId;
        this.quantity = quantity;
    }

    public UUID getOperationId() {
        return operationId;
    }

    public void setOperationId(UUID operationId) {
        this.operationId = operationId;
    }

    public UUID getWorkerId() {
        return workerId;
    }

    public void setWorkerId(UUID workerId) {
        this.workerId = workerId;
    }

    public long getQuantity() {
        return quantity;
    }

    public void setQuantity(long quantity) {
        this.quantity = quantity;
    }
}
