package com.project.domain;

import jakarta.persistence.*;
import java.io.Serializable;
import java.time.LocalDate;

/**
 * Entitat d'ASSOCIACIÓ ENROLLMENT (inscripció d'un empleat a un curs).
 *
 * QUAN @ManyToMany NO N'HI HA PROU
 * La relació empleat-curs és N:M (un empleat fa molts cursos i un curs té molts empleats),
 * però la relació té DADES PRÒPIES: data d'inscripció, data de finalització, nota i si
 * està activa. Una taula pont de @ManyToMany només pot tenir les dues claus foranes.
 *
 * Solució: convertir la taula pont en una ENTITAT amb dues relacions @ManyToOne.
 *   Employee 1 ── N Enrollment N ── 1 Course
 *
 * Comparació amb Employee <-> Project (@ManyToMany "pur"):
 *   - employee_project: només (employee_id, project_id). La gestiona Hibernate.
 *   - enrollments: té id propi i columnes pròpies. La gestionem nosaltres com qualsevol entitat.
 *
 * A més, una entitat d'associació pot repetir la parella (empleat, curs): un empleat pot
 * tornar a fer un curs que ja havia acabat. Amb @ManyToMany i un Set seria impossible.
 */
@Entity
@Table(name = "enrollments")
public class Enrollment implements Serializable {

    private static final long serialVersionUID = 1L;

    public static final int MIN_GRADE = 0;
    public static final int MAX_GRADE = 10;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "enrollmentId")
    private Long enrollmentId;

    // Dues relacions @ManyToOne: Enrollment és el costat PROPIETARI de totes dues (té les FK).
    // LAZY: @ManyToOne és EAGER per defecte; carreguem empleat i curs amb JOIN FETCH quan calgui.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_id", nullable = false)
    private Course course;

    // java.time.LocalDate: Hibernate el mapeja directament (no cal @Temporal, que és de java.util.Date).
    @Column(name = "enrollmentDate", nullable = false)
    private LocalDate enrollmentDate;

    // Nullable: fins que no s'acaba el curs no hi ha data ni nota.
    @Column(name = "completionDate")
    private LocalDate completionDate;

    // Integer (i no int) perquè pugui ser null.
    @Column(name = "grade")
    private Integer grade;

    @Column(name = "active", nullable = false)
    private boolean active;

    public Enrollment() {}

    // Package-private: les inscripcions es creen amb Employee.enrollIn(), que omple els dos costats.
    Enrollment(Employee employee, Course course, LocalDate enrollmentDate) {
        this.employee = employee;
        this.course = course;
        this.enrollmentDate = enrollmentDate;
        this.active = true;
    }

    // ═══════════════════════════════════════════════════════════════════
    // LÒGICA DE NEGOCI: els canvis d'estat es fan amb mètodes que validen,
    // no amb setters lliures. Així una inscripció mai queda en un estat incoherent.
    // ═══════════════════════════════════════════════════════════════════

    // Acaba la inscripció: guarda data i nota i la desactiva.
    public void complete(LocalDate date, int grade) {
        if (!active) {
            throw new IllegalStateException("La inscripció " + enrollmentId + " ja no està activa");
        }
        if (grade < MIN_GRADE || grade > MAX_GRADE) {
            throw new IllegalArgumentException("La nota ha d'estar entre " + MIN_GRADE + " i " + MAX_GRADE);
        }
        if (date.isBefore(enrollmentDate)) {
            throw new IllegalArgumentException("La data de finalització no pot ser anterior a la d'inscripció");
        }
        this.completionDate = date;
        this.grade = grade;
        this.active = false;
    }

    public boolean isPassed() {
        return grade != null && grade >= 5;
    }

    // ═══════════════════════════════════════════════════════════════════
    // GETTERS (sense setters per als camps d'estat)
    // ═══════════════════════════════════════════════════════════════════

    public Long getEnrollmentId() { return enrollmentId; }
    public void setEnrollmentId(Long enrollmentId) { this.enrollmentId = enrollmentId; }
    public Employee getEmployee() { return employee; }
    public Course getCourse() { return course; }
    public LocalDate getEnrollmentDate() { return enrollmentDate; }
    public LocalDate getCompletionDate() { return completionDate; }
    public Integer getGrade() { return grade; }
    public boolean isActive() { return active; }

    // Només per als mètodes d'ajuda d'Employee (desvincular abans de l'orphanRemoval).
    void detach() {
        this.employee = null;
        this.course = null;
    }

    // toString() sense employee ni course: poden ser proxies LAZY amb la sessió tancada.
    @Override
    public String toString() {
        return String.format("Enrollment [ID=%d, Data=%s, Activa=%s, Nota=%s]",
                enrollmentId, enrollmentDate, active, grade == null ? "-" : grade);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Enrollment other)) return false;
        return enrollmentId != null && enrollmentId.equals(other.getEnrollmentId());
    }

    @Override
    public int hashCode() {
        return Enrollment.class.hashCode();
    }
}
