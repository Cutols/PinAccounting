package ua.ternopil.pinaccounting.pinaccounting.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class Project {
    private UUID id = UUID.randomUUID();
    private String name = "";
    private String createdDate = "";
    private String accentColor = "#4F46E5";
    private List<UUID> workerIds = new ArrayList<>();
    private List<String> categories = new ArrayList<>();
    private List<Operation> operations = new ArrayList<>();
    private Map<String, WorkAssignment> assignments = new LinkedHashMap<>();
    private Map<String, String> workerCategories = new LinkedHashMap<>();

    public Project() {
    }

    public Project(String name, String createdDate) {
        this.name = name;
        this.createdDate = createdDate;
    }

    public static String assignmentKey(UUID operationId, UUID workerId) {
        return operationId + "_" + workerId;
    }

    public WorkAssignment getAssignment(UUID operationId, UUID workerId) {
        return assignments.get(assignmentKey(operationId, workerId));
    }

    public void putAssignment(WorkAssignment assignment) {
        assignments.put(assignmentKey(assignment.getOperationId(), assignment.getWorkerId()), assignment);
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

    public String getCreatedDate() {
        return createdDate;
    }

    public void setCreatedDate(String createdDate) {
        this.createdDate = createdDate;
    }

    public String getAccentColor() {
        return accentColor;
    }

    public void setAccentColor(String accentColor) {
        this.accentColor = accentColor;
    }

    public List<UUID> getWorkerIds() {
        return workerIds;
    }

    public void setWorkerIds(List<UUID> workerIds) {
        this.workerIds = workerIds == null ? new ArrayList<>() : workerIds;
    }

    public List<String> getCategories() {
        return categories;
    }

    public void setCategories(List<String> categories) {
        this.categories = categories == null ? new ArrayList<>() : categories;
    }

    public List<Operation> getOperations() {
        return operations;
    }

    public void setOperations(List<Operation> operations) {
        this.operations = operations == null ? new ArrayList<>() : operations;
    }

    public Map<String, WorkAssignment> getAssignments() {
        return assignments;
    }

    public void setAssignments(Map<String, WorkAssignment> assignments) {
        this.assignments = assignments == null ? new LinkedHashMap<>() : assignments;
    }

    public Map<String, String> getWorkerCategories() {
        return workerCategories;
    }

    public void setWorkerCategories(Map<String, String> workerCategories) {
        this.workerCategories = workerCategories == null ? new LinkedHashMap<>() : workerCategories;
    }
}
