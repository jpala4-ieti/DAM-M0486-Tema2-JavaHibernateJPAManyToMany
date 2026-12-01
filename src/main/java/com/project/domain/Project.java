package com.project.domain;

import jakarta.persistence.*;
import java.io.Serializable;
import java.util.HashSet;
import java.util.Set;

/**
 * Entitat PROJECT (projecte).
 *
 * És el costat INVERS de la relació N:M amb Employee (té mappedBy).
 * Hibernate NOMÉS mira el costat propietari (Employee.projects) per escriure la taula pont:
 * afegir un empleat només a project.getEmployees() NO es desa a la BBDD.
 */
@Entity
@Table(name = "projects")
public class Project implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "projectId")
    private Long projectId;

    // unique = true: no hi pot haver dos projectes amb el mateix nom (restricció UNIQUE).
    @Column(name = "name", nullable = false, unique = true, length = 100)
    private String name;

    @Column(name = "description", length = 500)
    private String description;

    // @Enumerated(STRING): es desa el text "ACTIU", "PLANIFICAT"...
    // Sense aquesta anotació es desaria la posició (0, 1, 2) i canviar l'ordre de l'enum
    // corrompria les dades.
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ProjectStatus status;

    // RELACIÓ MANY-TO-MANY, costat INVERS:
    // - mappedBy = "projects": el camp "projects" d'Employee és qui defineix la taula pont.
    // - Sense cascade: el propietari ja s'encarrega de la relació.
    @ManyToMany(mappedBy = "projects", fetch = FetchType.LAZY)
    private Set<Employee> employees = new HashSet<>();

    public Project() {}

    public Project(String name, String description, ProjectStatus status) {
        this.name = name;
        this.description = description;
        this.status = status;
    }

    // ═══════════════════════════════════════════════════════════════════
    // GETTERS I SETTERS
    // ═══════════════════════════════════════════════════════════════════

    public Long getProjectId() { return projectId; }
    public void setProjectId(Long projectId) { this.projectId = projectId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public ProjectStatus getStatus() { return status; }
    public void setStatus(ProjectStatus status) { this.status = status; }
    public Set<Employee> getEmployees() { return employees; }

    // ═══════════════════════════════════════════════════════════════════
    // MÈTODES D'AJUDA
    // ═══════════════════════════════════════════════════════════════════

    // Deleguen en Employee: la lògica de la relació és en un sol lloc (el propietari)
    // i així el canvi també queda al costat que Hibernate desa.
    public void addEmployee(Employee employee) {
        employee.addProject(this);
    }

    public void removeEmployee(Employee employee) {
        employee.removeProject(this);
    }

    // Abans d'esborrar un projecte cal treure'l de tots els empleats:
    // si no, quedarien files a la taula pont apuntant a un projecte que ja no existeix.
    public void removeAllEmployees() {
        for (Employee employee : new HashSet<>(employees)) {
            removeEmployee(employee);
        }
    }

    // toString() sense la col·lecció d'empleats (vegeu Employee.toString()).
    @Override
    public String toString() {
        return String.format("Project [ID=%d, Nom=%s, Estat=%s]", projectId, name, status);
    }

    // Mateix criteri que Employee: igualtat per id i hashCode constant.
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Project other)) return false;
        return projectId != null && projectId.equals(other.getProjectId());
    }

    @Override
    public int hashCode() {
        return Project.class.hashCode();
    }
}
