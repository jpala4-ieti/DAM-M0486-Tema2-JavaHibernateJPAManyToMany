package com.project.dao;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

import org.hibernate.Hibernate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.project.domain.Course;
import com.project.domain.Employee;
import com.project.domain.Enrollment;
import com.project.support.DatabaseTestBase;

/**
 * Tests de l'ENTITAT D'ASSOCIACIÓ Enrollment (Employee 1 ── N Enrollment N ── 1 Course).
 *
 * A diferència de la taula pont de @ManyToMany, aquí la relació té dades pròpies
 * (dates, nota, activa) i regles de negoci (places, no repetir inscripcions actives).
 */
@DisplayName("Entitat d'associació Enrollment (Employee <-> Course)")
class EnrollmentTest extends DatabaseTestBase {

    private static final LocalDate DAY = LocalDate.of(2026, 9, 14);

    private Employee anna;
    private Employee pau;
    private Employee laia;
    private Course java;     // 2 places
    private Course scrum;    // 10 places

    @BeforeEach
    void createData() {
        anna = Manager.addEmployee("Anna", "Roig", 30000);
        pau = Manager.addEmployee("Pau", "Mas", 31000);
        laia = Manager.addEmployee("Laia", "Puig", 45000);
        java = Manager.addCourse("Java 21", 20, 2);
        scrum = Manager.addCourse("Scrum", 10, 10);
    }

    private long enrollmentsOf(Long employeeId, Long courseId) {
        return sessionFactory().fromSession(session ->
            session.createNativeQuery(
                    "SELECT COUNT(*) FROM enrollments WHERE employee_id = :e AND course_id = :c", Long.class)
                .setParameter("e", employeeId)
                .setParameter("c", courseId)
                .getSingleResult());
    }

    private Enrollment reload(Long enrollmentId) {
        return Manager.findById(Enrollment.class, enrollmentId);
    }

    @Nested
    @DisplayName("Inscriure (enrollEmployee)")
    class Enroll {

        @Test
        @DisplayName("Desa la inscripció activa amb les dues claus foranes i la data")
        void enroll() {
            Enrollment en = Manager.enrollEmployee(anna.getEmployeeId(), java.getCourseId(), DAY);

            assertNotNull(en.getEnrollmentId());
            assertEquals(1, enrollmentsOf(anna.getEmployeeId(), java.getCourseId()));
            Enrollment reloaded = reload(en.getEnrollmentId());
            assertTrue(reloaded.isActive());
            assertEquals(DAY, reloaded.getEnrollmentDate(), "LocalDate es desa i es recupera igual");
            assertNull(reloaded.getCompletionDate());
            assertNull(reloaded.getGrade());
        }

        @Test
        @DisplayName("Empleat o curs inexistents: IllegalArgumentException i no es desa res")
        void missingEntities() {
            assertThrows(IllegalArgumentException.class, () -> Manager.enrollEmployee(9999L, java.getCourseId(), DAY));
            assertThrows(IllegalArgumentException.class, () -> Manager.enrollEmployee(anna.getEmployeeId(), 9999L, DAY));
            assertEquals(0, countRows("enrollments"));
        }

        @Test
        @DisplayName("No es pot tenir dues inscripcions ACTIVES al mateix curs")
        void noDuplicateActive() {
            Manager.enrollEmployee(anna.getEmployeeId(), java.getCourseId(), DAY);

            assertThrows(IllegalStateException.class,
                () -> Manager.enrollEmployee(anna.getEmployeeId(), java.getCourseId(), DAY.plusDays(1)));

            assertEquals(1, countRows("enrollments"));
        }

        @Test
        @DisplayName("Un curs ple rebutja inscripcions; en acabar-ne una, la plaça queda lliure")
        void seatsLimit() {
            Enrollment annaJava = Manager.enrollEmployee(anna.getEmployeeId(), java.getCourseId(), DAY);
            Manager.enrollEmployee(pau.getEmployeeId(), java.getCourseId(), DAY);

            assertThrows(IllegalStateException.class,
                () -> Manager.enrollEmployee(laia.getEmployeeId(), java.getCourseId(), DAY));

            Manager.completeEnrollment(annaJava.getEnrollmentId(), DAY.plusDays(30), 7);

            assertDoesNotThrow(() -> Manager.enrollEmployee(laia.getEmployeeId(), java.getCourseId(), DAY.plusDays(31)));
            assertEquals(3, countRows("enrollments"), "La inscripció acabada es manté com a historial");
        }

        @Test
        @DisplayName("Es pot tornar a fer un curs acabat: la parella (empleat, curs) es repeteix")
        void reEnrollAfterCompletion() {
            Enrollment first = Manager.enrollEmployee(anna.getEmployeeId(), java.getCourseId(), DAY);
            Manager.completeEnrollment(first.getEnrollmentId(), DAY.plusDays(30), 3);

            Manager.enrollEmployee(anna.getEmployeeId(), java.getCourseId(), DAY.plusDays(40));

            assertEquals(2, enrollmentsOf(anna.getEmployeeId(), java.getCourseId()),
                "Amb @ManyToMany, la taula pont no admetria aquesta repetició");
        }
    }

    @Nested
    @DisplayName("Acabar (completeEnrollment)")
    class Complete {

        @Test
        @DisplayName("Desa data i nota i desactiva la inscripció (dirty checking)")
        void complete() {
            Enrollment en = Manager.enrollEmployee(anna.getEmployeeId(), java.getCourseId(), DAY);

            Manager.completeEnrollment(en.getEnrollmentId(), DAY.plusDays(30), 8);

            Enrollment reloaded = reload(en.getEnrollmentId());
            assertFalse(reloaded.isActive());
            assertEquals(Integer.valueOf(8), reloaded.getGrade());
            assertEquals(DAY.plusDays(30), reloaded.getCompletionDate());
        }

        @Test
        @DisplayName("Acabar dues vegades: IllegalStateException i la nota de la BBDD no canvia")
        void completeTwice() {
            Enrollment en = Manager.enrollEmployee(anna.getEmployeeId(), java.getCourseId(), DAY);
            Manager.completeEnrollment(en.getEnrollmentId(), DAY.plusDays(30), 8);

            assertThrows(IllegalStateException.class,
                () -> Manager.completeEnrollment(en.getEnrollmentId(), DAY.plusDays(40), 10));

            assertEquals(Integer.valueOf(8), reload(en.getEnrollmentId()).getGrade());
        }

        @Test
        @DisplayName("Una nota fora de 0..10 fa rollback: la inscripció continua activa")
        void invalidGrade() {
            Enrollment en = Manager.enrollEmployee(anna.getEmployeeId(), java.getCourseId(), DAY);

            assertThrows(IllegalArgumentException.class,
                () -> Manager.completeEnrollment(en.getEnrollmentId(), DAY.plusDays(30), 12));

            assertTrue(reload(en.getEnrollmentId()).isActive());
        }

        @Test
        @DisplayName("Una inscripció inexistent llança IllegalArgumentException")
        void missingEnrollment() {
            assertThrows(IllegalArgumentException.class, () -> Manager.completeEnrollment(9999L, DAY, 5));
        }
    }

    @Nested
    @DisplayName("Anul·lar i esborrar")
    class CancelAndDelete {

        @Test
        @DisplayName("Anul·lar una inscripció activa l'esborra (orphanRemoval)")
        void cancelActive() {
            Enrollment en = Manager.enrollEmployee(anna.getEmployeeId(), java.getCourseId(), DAY);

            assertTrue(Manager.cancelEnrollment(en.getEnrollmentId()));

            assertEquals(0, countRows("enrollments"));
            assertNotNull(Manager.findById(Employee.class, anna.getEmployeeId()), "L'empleat no s'esborra");
            assertNotNull(Manager.findById(Course.class, java.getCourseId()), "El curs no s'esborra");
        }

        @Test
        @DisplayName("Una inscripció acabada no es pot anul·lar; una d'inexistent retorna false")
        void cancelCompletedOrMissing() {
            Enrollment en = Manager.enrollEmployee(anna.getEmployeeId(), java.getCourseId(), DAY);
            Manager.completeEnrollment(en.getEnrollmentId(), DAY.plusDays(30), 6);

            assertThrows(IllegalStateException.class, () -> Manager.cancelEnrollment(en.getEnrollmentId()));
            assertEquals(1, countRows("enrollments"));
            assertFalse(Manager.cancelEnrollment(9999L));
        }

        @Test
        @DisplayName("Un curs amb inscripcions no es pot esborrar (Course no té cascade)")
        void deleteCourseWithEnrollments() {
            Manager.enrollEmployee(anna.getEmployeeId(), java.getCourseId(), DAY);

            assertThrows(IllegalStateException.class, () -> Manager.deleteCourse(java.getCourseId()));

            assertEquals(2, countRows("courses"));
            assertEquals(1, countRows("enrollments"));
        }

        @Test
        @DisplayName("Un curs sense inscripcions sí que es pot esborrar; un d'inexistent retorna false")
        void deleteCourseWithoutEnrollments() {
            assertTrue(Manager.deleteCourse(scrum.getCourseId()));
            assertFalse(Manager.deleteCourse(scrum.getCourseId()));
            assertEquals(1, countRows("courses"));
        }

        @Test
        @DisplayName("Una inscripció sense empleat ni curs no es pot desar (NOT NULL a les FK)")
        void requiresEmployeeAndCourse() {
            assertThrows(RuntimeException.class, () ->
                sessionFactory().inTransaction(session -> session.persist(new Enrollment())));
            assertEquals(0, countRows("enrollments"));
        }
    }

    @Nested
    @DisplayName("Consultes")
    class Queries {

        @Test
        @DisplayName("findActiveEnrollments: només les actives, amb empleat i curs carregats (JOIN FETCH)")
        void activeEnrollments() {
            Enrollment old = Manager.enrollEmployee(anna.getEmployeeId(), java.getCourseId(), DAY);
            Manager.completeEnrollment(old.getEnrollmentId(), DAY.plusDays(10), 9);
            Manager.enrollEmployee(pau.getEmployeeId(), scrum.getCourseId(), DAY.plusDays(5));
            Manager.enrollEmployee(laia.getEmployeeId(), java.getCourseId(), DAY.plusDays(1));

            List<Enrollment> active = Manager.findActiveEnrollments();

            assertEquals(2, active.size());
            assertTrue(active.stream().allMatch(e -> Hibernate.isInitialized(e.getEmployee())
                    && Hibernate.isInitialized(e.getCourse())));
            // Ordenades per data: Laia (dia +1) abans que Pau (dia +5). Es pot llegir fora de la sessió.
            assertEquals("Laia Puig", active.get(0).getEmployee().getFullName());
            assertEquals("Scrum", active.get(1).getCourse().getTitle());
        }

        @Test
        @DisplayName("findEnrollmentHistory: totes les de l'empleat (actives i acabades), per data")
        void history() {
            Enrollment first = Manager.enrollEmployee(anna.getEmployeeId(), java.getCourseId(), DAY);
            Manager.completeEnrollment(first.getEnrollmentId(), DAY.plusDays(30), 4);
            Manager.enrollEmployee(anna.getEmployeeId(), java.getCourseId(), DAY.plusDays(40));
            Manager.enrollEmployee(anna.getEmployeeId(), scrum.getCourseId(), DAY.plusDays(20));
            Manager.enrollEmployee(pau.getEmployeeId(), scrum.getCourseId(), DAY);

            List<String> history = Manager.findEnrollmentHistory(anna.getEmployeeId()).stream()
                    .map(e -> e.getCourse().getTitle() + (e.isActive() ? "*" : ""))
                    .collect(Collectors.toList());

            assertEquals(List.of("Java 21", "Scrum*", "Java 21*"), history);
            assertTrue(Manager.findEnrollmentHistory(laia.getEmployeeId()).isEmpty());
        }

        @Test
        @DisplayName("findCoursesWithFreeSeats (subconsulta): un curs ple no hi surt")
        void freeSeats() {
            Manager.enrollEmployee(anna.getEmployeeId(), java.getCourseId(), DAY);
            assertEquals(List.of("Java 21", "Scrum"), titles(Manager.findCoursesWithFreeSeats()));

            Manager.enrollEmployee(pau.getEmployeeId(), java.getCourseId(), DAY);
            assertEquals(List.of("Scrum"), titles(Manager.findCoursesWithFreeSeats()));
        }

        private List<String> titles(List<Course> courses) {
            return courses.stream().map(Course::getTitle).collect(Collectors.toList());
        }
    }
}
