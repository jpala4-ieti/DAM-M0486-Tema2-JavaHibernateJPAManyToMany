package com.project.domain;

import jakarta.persistence.*;
import java.io.Serializable;
import java.util.HashSet;
import java.util.Set;

/**
 * Entitat COURSE (curs de formació).
 *
 * Els empleats s'hi inscriuen a través de l'entitat d'associació Enrollment.
 * Course és el costat INVERS de la relació 1:N amb Enrollment (la FK és a enrollments).
 */
@Entity
@Table(name = "courses")
public class Course implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "courseId")
    private Long courseId;

    @Column(name = "title", nullable = false, unique = true, length = 100)
    private String title;

    @Column(name = "hours", nullable = false)
    private int hours;

    // Places màximes: el Manager no deixa fer més inscripcions ACTIVES que places.
    @Column(name = "maxSeats", nullable = false)
    private int maxSeats;

    // Costat INVERS de la relació amb Enrollment.
    // SENSE cascade ni orphanRemoval: les inscripcions "pertanyen" a l'empleat (vegeu Employee).
    // Esborrar un curs que té inscripcions no es permet (Manager.deleteCourse): es perdria l'historial.
    @OneToMany(mappedBy = "course", fetch = FetchType.LAZY)
    private Set<Enrollment> enrollments = new HashSet<>();

    public Course() {}

    public Course(String title, int hours, int maxSeats) {
        this.title = title;
        this.hours = hours;
        this.maxSeats = maxSeats;
    }

    public Long getCourseId() { return courseId; }
    public void setCourseId(Long courseId) { this.courseId = courseId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public int getHours() { return hours; }
    public void setHours(int hours) { this.hours = hours; }
    public int getMaxSeats() { return maxSeats; }
    public void setMaxSeats(int maxSeats) { this.maxSeats = maxSeats; }

    // Sense setter: les inscripcions es creen amb Employee.enrollIn().
    public Set<Enrollment> getEnrollments() { return enrollments; }

    @Override
    public String toString() {
        return String.format("Course [ID=%d, Títol=%s, Hores=%d, Places=%d]", courseId, title, hours, maxSeats);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Course other)) return false;
        return courseId != null && courseId.equals(other.getCourseId());
    }

    @Override
    public int hashCode() {
        return Course.class.hashCode();
    }
}
