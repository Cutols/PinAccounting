package ua.ternopil.pinaccounting.pinaccounting.model;

import java.util.ArrayList;
import java.util.List;

public class PayrollData {
    private List<Worker> workers = new ArrayList<>();
    private List<Project> projects = new ArrayList<>();

    public PayrollData() {
    }

    public List<Worker> getWorkers() {
        return workers;
    }

    public void setWorkers(List<Worker> workers) {
        this.workers = workers == null ? new ArrayList<>() : workers;
    }

    public List<Project> getProjects() {
        return projects;
    }

    public void setProjects(List<Project> projects) {
        this.projects = projects == null ? new ArrayList<>() : projects;
    }
}
