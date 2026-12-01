package com.project.domain;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * TESTS UNITARIS del model (sense base de dades).
 *
 * Comproven que els mètodes d'ajuda mantenen els DOS costats de les relacions,
 * les regles de negoci de l'entitat d'associació Enrollment i que equals/hashCode són estables. Són ràpids perquè no obren cap sessió.
 *
 * Estructura de cada test (AAA):
 * 1. ARRANGE (Preparar) - Crear objectes necessaris
 * 2. ACT (Actuar)       - Executar l'acció a testejar
 * 3. ASSERT (Afirmar)   - Verificar el resultat esperat
 */
@DisplayName("Model de domini (sense BBDD)")
class DomainModelTest {

    // @Nested: agrupa tests relacionats dins d'una classe interna.
    @Nested
    @DisplayName("Mètodes d'ajuda N:M (Employee <-> Project)")
    class ManyToManyHelpers {

        @Test
        @DisplayName("addProject actualitza els dos costats")
        void addProjectUpdatesBothSides() {
            Employee e = new Employee("Anna", "Roig", 30000);
            Project p = new Project("Web", "desc", ProjectStatus.ACTIU);

            e.addProject(p);

            assertTrue(e.getProjects().contains(p), "El projecte ha de ser a l'empleat (costat propietari)");
            assertTrue(p.getEmployees().contains(e), "L'empleat ha de ser al projecte (costat invers)");
        }

        @Test
        @DisplayName("removeProject actualitza els dos costats")
        void removeProjectUpdatesBothSides() {
            Employee e = new Employee("Anna", "Roig", 30000);
            Project p = new Project("Web", "desc", ProjectStatus.ACTIU);
            e.addProject(p);

            e.removeProject(p);

            assertTrue(e.getProjects().isEmpty());
            assertTrue(p.getEmployees().isEmpty());
        }

        @Test
        @DisplayName("Project.addEmployee delega en el propietari i omple els dos costats")
        void addEmployeeFromInverseSide() {
            Employee e = new Employee("Anna", "Roig", 30000);
            Project p = new Project("Web", "desc", ProjectStatus.ACTIU);

            p.addEmployee(e);

            assertTrue(e.getProjects().contains(p), "Ha de quedar al costat propietari, que és el que es desa");
            assertTrue(p.getEmployees().contains(e));
        }

        @Test
        @DisplayName("Project.removeEmployee treu la relació dels dos costats")
        void removeEmployeeFromInverseSide() {
            Employee e = new Employee("Anna", "Roig", 30000);
            Project p = new Project("Web", "desc", ProjectStatus.ACTIU);
            p.addEmployee(e);

            p.removeEmployee(e);

            assertFalse(e.getProjects().contains(p));
            assertFalse(p.getEmployees().contains(e));
        }

        @Test
        @DisplayName("removeAllProjects deixa l'empleat sense projectes i els projectes sense l'empleat")
        void removeAllProjects() {
            Employee e = new Employee("Anna", "Roig", 30000);
            Project p1 = new Project("Web", null, ProjectStatus.ACTIU);
            Project p2 = new Project("App", null, ProjectStatus.ACTIU);
            Project p3 = new Project("Intranet", null, ProjectStatus.PLANIFICAT);
            e.addProject(p1);
            e.addProject(p2);
            e.addProject(p3);

            // Si el mètode recorregués la col·lecció original llançaria ConcurrentModificationException
            assertDoesNotThrow(e::removeAllProjects);

            assertTrue(e.getProjects().isEmpty());
            assertAll(
                () -> assertTrue(p1.getEmployees().isEmpty()),
                () -> assertTrue(p2.getEmployees().isEmpty()),
                () -> assertTrue(p3.getEmployees().isEmpty()));
        }

        @Test
        @DisplayName("removeAllEmployees deixa el projecte sense empleats")
        void removeAllEmployees() {
            Project p = new Project("Web", null, ProjectStatus.ACTIU);
            Employee e1 = new Employee("Anna", "Roig", 30000);
            Employee e2 = new Employee("Pau", "Mas", 31000);
            p.addEmployee(e1);
            p.addEmployee(e2);

            p.removeAllEmployees();

            assertTrue(p.getEmployees().isEmpty());
            assertTrue(e1.getProjects().isEmpty());
            assertTrue(e2.getProjects().isEmpty());
        }

        @Test
        @DisplayName("Afegir dues vegades el mateix projecte no el duplica (Set)")
        void addingTwiceDoesNotDuplicate() {
            Employee e = new Employee("Anna", "Roig", 30000);
            Project p = new Project("Web", null, ProjectStatus.ACTIU);

            e.addProject(p);
            e.addProject(p);

            assertEquals(1, e.getProjects().size());
            assertEquals(1, p.getEmployees().size());
        }
    }

    @Nested
    @DisplayName("Entitat d'associació Enrollment")
    class EnrollmentHelpers {

        private final LocalDate start = LocalDate.of(2026, 9, 14);

        @Test
        @DisplayName("enrollIn crea una inscripció activa i l'afegeix a l'empleat i al curs")
        void enrollInUpdatesBothSides() {
            Employee e = new Employee("Anna", "Roig", 30000);
            Course c = new Course("Java 21", 20, 3);

            Enrollment en = e.enrollIn(c, start);

            assertSame(e, en.getEmployee());
            assertSame(c, en.getCourse());
            assertTrue(en.isActive());
            assertEquals(start, en.getEnrollmentDate());
            assertNull(en.getGrade());
            assertTrue(e.getEnrollments().contains(en));
            assertTrue(c.getEnrollments().contains(en));
        }

        @Test
        @DisplayName("Un empleat es pot inscriure dues vegades al mateix curs (no és un Set de cursos)")
        void sameCourseTwice() {
            Employee e = new Employee("Anna", "Roig", 30000);
            Course c = new Course("Java 21", 20, 3);

            e.enrollIn(c, start);
            e.enrollIn(c, start.plusMonths(2));

            assertEquals(2, e.getEnrollments().size(), "Amb @ManyToMany i un Set això seria impossible");
            assertEquals(2, c.getEnrollments().size());
        }

        @Test
        @DisplayName("removeEnrollment treu la inscripció dels dos costats i la desvincula")
        void removeEnrollment() {
            Employee e = new Employee("Anna", "Roig", 30000);
            Course c = new Course("Java 21", 20, 3);
            Enrollment en = e.enrollIn(c, start);

            e.removeEnrollment(en);

            assertTrue(e.getEnrollments().isEmpty());
            assertTrue(c.getEnrollments().isEmpty());
            assertNull(en.getEmployee());
            assertNull(en.getCourse());
        }

        @Test
        @DisplayName("complete() guarda data i nota i desactiva la inscripció")
        void complete() {
            Enrollment en = new Employee("Anna", "Roig", 1).enrollIn(new Course("Java 21", 20, 3), start);

            en.complete(start.plusDays(30), 7);

            assertFalse(en.isActive());
            assertEquals(Integer.valueOf(7), en.getGrade());
            assertEquals(start.plusDays(30), en.getCompletionDate());
            assertTrue(en.isPassed());
        }

        @Test
        @DisplayName("complete() rebutja una inscripció que ja no està activa")
        void completeTwice() {
            Enrollment en = new Employee("Anna", "Roig", 1).enrollIn(new Course("Java 21", 20, 3), start);
            en.complete(start.plusDays(30), 7);

            assertThrows(IllegalStateException.class, () -> en.complete(start.plusDays(40), 9));
            assertEquals(Integer.valueOf(7), en.getGrade(), "La nota no canvia");
        }

        @Test
        @DisplayName("complete() rebutja notes fora de 0..10 i dates anteriors a la inscripció")
        void completeValidations() {
            Enrollment en = new Employee("Anna", "Roig", 1).enrollIn(new Course("Java 21", 20, 3), start);

            assertThrows(IllegalArgumentException.class, () -> en.complete(start.plusDays(1), 11));
            assertThrows(IllegalArgumentException.class, () -> en.complete(start.plusDays(1), -1));
            assertThrows(IllegalArgumentException.class, () -> en.complete(start.minusDays(1), 5));
            assertTrue(en.isActive(), "Una validació fallida no canvia l'estat");
        }

        @Test
        @DisplayName("isPassed: aprovat amb 5 o més; sense nota no està aprovat")
        void passed() {
            Course c = new Course("Java 21", 20, 3);
            Employee e = new Employee("Anna", "Roig", 1);
            Enrollment five = e.enrollIn(c, start);
            Enrollment four = e.enrollIn(c, start);
            Enrollment none = e.enrollIn(c, start);

            five.complete(start, 5);
            four.complete(start, 4);

            assertTrue(five.isPassed());
            assertFalse(four.isPassed());
            assertFalse(none.isPassed());
        }
    }

    @Nested
    @DisplayName("equals() i hashCode()")
    class EqualsAndHashCode {

        @Test
        @DisplayName("Dues entitats noves (sense id) no són iguals encara que tinguin les mateixes dades")
        void newEntitiesAreDifferent() {
            Employee a = new Employee("Anna", "Roig", 30000);
            Employee b = new Employee("Anna", "Roig", 30000);

            assertNotEquals(a, b);
            assertEquals(a, a, "Una entitat sempre és igual a ella mateixa");
        }

        @Test
        @DisplayName("Dues instàncies amb el mateix id són iguals")
        void sameIdMeansEqual() {
            Project a = new Project("Web", null, ProjectStatus.ACTIU);
            Project b = new Project("Un altre nom", null, ProjectStatus.COMPLETAT);
            a.setProjectId(7L);
            b.setProjectId(7L);

            assertEquals(a, b);
            assertEquals(a.hashCode(), b.hashCode());
        }

        @Test
        @DisplayName("Ids diferents són entitats diferents")
        void differentIdMeansDifferent() {
            Course a = new Course("Java 21", 20, 3);
            Course b = new Course("Java 21", 20, 3);
            a.setCourseId(1L);
            b.setCourseId(2L);

            assertNotEquals(a, b);
        }

        @Test
        @DisplayName("Una entitat no és igual a una d'un altre tipus amb el mateix id ni a null")
        void notEqualToOtherTypes() {
            Employee e = new Employee("Anna", "Roig", 30000);
            Project p = new Project("Web", null, ProjectStatus.ACTIU);
            e.setEmployeeId(1L);
            p.setProjectId(1L);

            assertNotEquals(e, p);
            assertFalse(e.equals(null), "equals(null) ha de retornar false");
        }

        @Test
        @DisplayName("El hashCode no canvia quan la BBDD assigna l'id: l'entitat es troba al Set")
        void hashCodeIsStableWhenIdIsAssigned() {
            Employee e = new Employee("Anna", "Roig", 30000);
            Set<Employee> set = new HashSet<>();
            set.add(e);
            int before = e.hashCode();

            e.setEmployeeId(42L); // simula el que fa persist()

            assertEquals(before, e.hashCode());
            assertTrue(set.contains(e), "Si el hashCode canviés, el Set ja no la trobaria");
        }
    }

    @Nested
    @DisplayName("toString()")
    class ToStringTests {

        @Test
        @DisplayName("No inclou les col·leccions (evita recursió infinita en relacions bidireccionals)")
        void toStringHasNoCollections() {
            Employee e = new Employee("Anna", "Roig", 30000);
            Project p = new Project("Web Corporativa", null, ProjectStatus.ACTIU);
            e.addProject(p);

            String employeeText = assertDoesNotThrow(e::toString);
            String projectText = assertDoesNotThrow(p::toString);

            assertTrue(employeeText.contains("Anna Roig"));
            assertFalse(employeeText.contains("Web Corporativa"), "No ha de recórrer els projectes");
            assertFalse(projectText.contains("Anna"), "No ha de recórrer els empleats");
        }

        @Test
        @DisplayName("getFullName uneix nom i cognom")
        void fullName() {
            assertEquals("Anna Roig", new Employee("Anna", "Roig", 1).getFullName());
        }
    }
}
