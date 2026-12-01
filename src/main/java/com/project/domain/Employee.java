package com.project.domain;

import jakarta.persistence.*;
import java.io.Serializable;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

/**
 * Entitat EMPLOYEE (empleat).
 *
 * Participa en dues relacions N:M, cadascuna modelada d'una manera:
 * - N:M amb Project, amb @ManyToMany "pur": Employee és el costat PROPIETARI (@JoinTable)
 *   i Hibernate gestiona la taula pont employee_project.
 * - N:M amb Course, a través de l'ENTITAT D'ASSOCIACIÓ Enrollment (la relació té dades pròpies):
 *   Employee 1 ── N Enrollment N ── 1 Course. Aquí Employee és el costat INVERS (mappedBy).
 *
 * Les anotacions són de JPA (jakarta.persistence); qui les llegeix i genera el SQL és Hibernate.
 */
@Entity
@Table(name = "employees")
public class Employee implements Serializable {

    private static final long serialVersionUID = 1L;

    // @Id + @GeneratedValue(IDENTITY): la BBDD genera la clau (autoincrement).
    // Long (i no long): mentre l'entitat no s'ha desat, la clau és null.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "employeeId")
    private Long employeeId;

    // nullable = false -> la columna es crea amb NOT NULL.
    @Column(name = "firstName", nullable = false, length = 100)
    private String firstName;

    @Column(name = "lastName", nullable = false, length = 100)
    private String lastName;

    // Camp int: és el motiu pel qual cal hibernate.column_ordering_strategy=legacy amb SQLite.
    @Column(name = "salary")
    private int salary;

    // RELACIÓ ONE-TO-MANY amb l'entitat d'associació Enrollment. Costat INVERS:
    // - mappedBy = "employee": la FK employee_id és a la taula enrollments.
    // - CascadeType.ALL + orphanRemoval: les inscripcions són l'historial de l'EMPLEAT.
    //   Si s'esborra l'empleat, s'esborren; si es treu una inscripció de la col·lecció, també.
    // - Al costat de Course NO hi ha cascade: un curs no pot esborrar inscripcions d'empleats.
    @OneToMany(mappedBy = "employee", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private Set<Enrollment> enrollments = new HashSet<>();

    // RELACIÓ MANY-TO-MANY (un empleat treballa en molts projectes i un projecte té molts empleats).
    // Employee és el costat PROPIETARI perquè defineix @JoinTable. Quin costat ha de ser
    // propietari és una decisió de disseny: es tria el costat des del qual es modificarà la
    // relació habitualment (aquí, "assignar projectes a un empleat").
    // - name: nom de la taula pont (intermèdia).
    // - joinColumns: columna que apunta a AQUESTA entitat (employees).
    // - inverseJoinColumns: columna que apunta a l'ALTRA entitat (projects).
    // CASCADE: només PERSIST i MERGE. MAI REMOVE ni ALL en un @ManyToMany:
    //   esborrar un empleat esborraria els projectes, que són compartits amb altres empleats.
    // Set (i no List): evita files duplicades a la taula pont i l'excepció MultipleBagFetchException.
    @ManyToMany(cascade = {CascadeType.PERSIST, CascadeType.MERGE}, fetch = FetchType.LAZY)
    @JoinTable(
        name = "employee_project",
        joinColumns = @JoinColumn(name = "employee_id"),
        inverseJoinColumns = @JoinColumn(name = "project_id")
    )
    private Set<Project> projects = new HashSet<>();

    // Constructor sense arguments: obligatori, Hibernate crea els objectes amb reflexió.
    public Employee() {}

    public Employee(String firstName, String lastName, int salary) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.salary = salary;
    }

    // ═══════════════════════════════════════════════════════════════════
    // GETTERS I SETTERS
    // ═══════════════════════════════════════════════════════════════════

    public Long getEmployeeId() { return employeeId; }
    public void setEmployeeId(Long employeeId) { this.employeeId = employeeId; }
    public String getFirstName() { return firstName; }
    public void setFirstName(String firstName) { this.firstName = firstName; }
    public String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName; }
    public int getSalary() { return salary; }
    public void setSalary(int salary) { this.salary = salary; }

    // No hi ha setEnrollments() ni setProjects(): la col·lecció que gestiona Hibernate
    // no se substitueix mai. Es modifica amb els mètodes d'ajuda de sota.
    public Set<Enrollment> getEnrollments() { return enrollments; }
    public Set<Project> getProjects() { return projects; }

    public String getFullName() { return firstName + " " + lastName; }

    // ═══════════════════════════════════════════════════════════════════
    // MÈTODES D'AJUDA: mantenen sincronitzats ELS DOS costats de cada relació
    // ═══════════════════════════════════════════════════════════════════

    // ENTITAT D'ASSOCIACIÓ: crea la inscripció i l'afegeix als DOS costats (empleat i curs).
    // En fer commit, el CASCADE d'enrollments la desa (no cal persist()).
    public Enrollment enrollIn(Course course, LocalDate date) {
        Enrollment enrollment = new Enrollment(this, course, date);
        enrollments.add(enrollment);
        course.getEnrollments().add(enrollment);
        return enrollment;
    }

    // Amb orphanRemoval = true, la inscripció treta s'esborra de la BBDD en fer commit.
    public void removeEnrollment(Enrollment enrollment) {
        enrollments.remove(enrollment);
        if (enrollment.getCourse() != null) {
            enrollment.getCourse().getEnrollments().remove(enrollment);
        }
        enrollment.detach();
    }

    // N:M -> projects.add(project) és el que fa que Hibernate escrigui la fila a la taula pont,
    // perquè Employee és el propietari. La línia de Project només manté la memòria coherent.
    public void addProject(Project project) {
        projects.add(project);
        project.getEmployees().add(this);
    }

    public void removeProject(Project project) {
        projects.remove(project);
        project.getEmployees().remove(this);
    }

    // Treu l'empleat de tots els seus projectes (es recorre una còpia per
    // evitar ConcurrentModificationException).
    public void removeAllProjects() {
        for (Project project : new HashSet<>(projects)) {
            removeProject(project);
        }
    }

    // toString() SENSE col·leccions: en una relació bidireccional provocaria
    // consultes inesperades (LAZY), LazyInitializationException o recursió infinita.
    @Override
    public String toString() {
        return String.format("Employee [ID=%d, Nom=%s %s, Salari=%d]", employeeId, firstName, lastName, salary);
    }

    // EQUALS i HASHCODE estables, basats en l'id:
    // - Dues entitats són iguals si tenen el mateix id (una entitat sense id només és igual a ella mateixa).
    // - hashCode constant: no canvia quan la BBDD assigna l'id, de manera que l'entitat
    //   es pot desar en un Set abans i després de persistir-la.
    // - instanceof (i no getClass()): Hibernate pot crear proxies, que són subclasses.
    // - getEmployeeId() (i no el camp): en un proxy, el getter és el que retorna l'id real.
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Employee other)) return false;
        return employeeId != null && employeeId.equals(other.getEmployeeId());
    }

    @Override
    public int hashCode() {
        return Employee.class.hashCode();
    }
}
