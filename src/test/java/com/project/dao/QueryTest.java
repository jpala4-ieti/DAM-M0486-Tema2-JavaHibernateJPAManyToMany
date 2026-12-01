package com.project.dao;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.hibernate.Hibernate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.project.domain.Course;
import com.project.domain.Employee;
import com.project.domain.Enrollment;
import com.project.domain.Project;
import com.project.domain.ProjectStatus;
import com.project.support.DatabaseTestBase;

/**
 * Tests de les consultes HQL.
 *
 * Dades de partida (es creen abans de cada test):
 *   Anna  -> Web, App          Java 21: suspès (4) i després aprovat (9). Scrum: activa
 *   Pau   -> App                Java 21: aprovat (6)
 *   Laia  -> App, Intranet      (cap curs)
 *   Joan  -> (cap projecte)     (cap curs)
 *   Projectes: Web (ACTIU), App (ACTIU), Intranet (PLANIFICAT), Arxiu (COMPLETAT, sense empleats)
 */
@DisplayName("Consultes HQL")
class QueryTest extends DatabaseTestBase {

    private Employee anna, pau, laia, joan;
    private Project web, app, intranet, arxiu;

    @BeforeEach
    void createData() {
        anna = Manager.addEmployee("Anna", "Roig", 30000);
        pau = Manager.addEmployee("Pau", "Mas", 31000);
        laia = Manager.addEmployee("Laia", "Puig", 45000);
        joan = Manager.addEmployee("Joan", "Garcia", 35000);

        web = Manager.addProject("Web", null, ProjectStatus.ACTIU);
        app = Manager.addProject("App", null, ProjectStatus.ACTIU);
        intranet = Manager.addProject("Intranet", null, ProjectStatus.PLANIFICAT);
        arxiu = Manager.addProject("Arxiu", null, ProjectStatus.COMPLETAT);

        Manager.updateEmployeeProjects(anna.getEmployeeId(), Set.of(web, app));
        Manager.updateEmployeeProjects(pau.getEmployeeId(), Set.of(app));
        Manager.updateEmployeeProjects(laia.getEmployeeId(), Set.of(app, intranet));

        Course java = Manager.addCourse("Java 21", 20, 5);
        Course scrum = Manager.addCourse("Scrum", 10, 5);
        LocalDate date = LocalDate.of(2026, 9, 14);
        Enrollment first = Manager.enrollEmployee(anna.getEmployeeId(), java.getCourseId(), date);
        Manager.completeEnrollment(first.getEnrollmentId(), date.plusDays(30), 4);
        Enrollment second = Manager.enrollEmployee(anna.getEmployeeId(), java.getCourseId(), date.plusDays(40));
        Manager.completeEnrollment(second.getEnrollmentId(), date.plusDays(70), 9);
        Manager.enrollEmployee(anna.getEmployeeId(), scrum.getCourseId(), date.plusDays(70));
        Enrollment pauJava = Manager.enrollEmployee(pau.getEmployeeId(), java.getCourseId(), date);
        Manager.completeEnrollment(pauJava.getEnrollmentId(), date.plusDays(30), 6);

        statistics().clear(); // només comptem les consultes de cada test
    }

    private static List<String> names(List<Employee> employees) {
        return employees.stream().map(Employee::getFullName).collect(Collectors.toList());
    }

    @Nested
    @DisplayName("Consultes amb JOIN sobre la relació N:M")
    class JoinQueries {

        @Test
        @DisplayName("findEmployeesByProjectName retorna els empleats ordenats per cognom")
        void employeesByProjectName() {
            assertEquals(List.of("Pau Mas", "Laia Puig", "Anna Roig"), names(Manager.findEmployeesByProjectName("App")));
            assertEquals(List.of("Anna Roig"), names(Manager.findEmployeesByProjectName("Web")));
        }

        @Test
        @DisplayName("Un projecte inexistent retorna una llista buida (no null)")
        void employeesByMissingProject() {
            List<Employee> result = Manager.findEmployeesByProjectName("No existeix");
            assertNotNull(result);
            assertTrue(result.isEmpty());
        }

        @Test
        @DisplayName("Els paràmetres amb nom accepten text amb cometes (no hi ha injecció SQL)")
        void namedParameterWithQuotes() {
            Project p = Manager.addProject("L'Hospitalet", null, ProjectStatus.ACTIU);
            Manager.assignEmployeeToProject(joan.getEmployeeId(), p.getProjectId());

            assertEquals(List.of("Joan Garcia"), names(Manager.findEmployeesByProjectName("L'Hospitalet")));
            assertTrue(Manager.findEmployeesByProjectName("x' OR '1'='1").isEmpty());
        }

        @Test
        @DisplayName("findColleagues retorna els companys de projecte sense repetir i sense l'empleat")
        void colleagues() {
            // Anna comparteix App amb Pau i Laia (i Web amb ningú)
            assertEquals(List.of("Pau Mas", "Laia Puig"), names(Manager.findColleagues(anna.getEmployeeId())));
            // Laia comparteix App amb Anna i Pau
            assertEquals(List.of("Anna Roig", "Pau Mas"), names(Manager.findColleagues(laia.getEmployeeId())));
        }

        @Test
        @DisplayName("Un empleat sense projectes no té companys")
        void noColleagues() {
            assertTrue(Manager.findColleagues(joan.getEmployeeId()).isEmpty());
        }

        @Test
        @DisplayName("findEmployeesWithoutProjects fa servir IS EMPTY")
        void withoutProjects() {
            assertEquals(List.of("Joan Garcia"), names(Manager.findEmployeesWithoutProjects()));

            Manager.updateEmployeeProjects(pau.getEmployeeId(), Set.of());

            assertEquals(List.of("Pau Mas", "Joan Garcia"), names(Manager.findEmployeesWithoutProjects()));
        }
    }

    @Nested
    @DisplayName("Altres consultes")
    class OtherQueries {

        @Test
        @DisplayName("findEmployeesWhoPassed no repeteix qui ha fet el curs dues vegades (DISTINCT) ni inclou suspesos")
        void employeesWhoPassed() {
            // L'Anna té dues inscripcions a Java 21 (4 i 9): només la de 9 compta i surt un cop
            assertEquals(List.of("Anna Roig", "Pau Mas"), names(Manager.findEmployeesWhoPassed("Java 21")));
            assertTrue(Manager.findEmployeesWhoPassed("Scrum").isEmpty(), "La inscripció a Scrum encara és activa");
        }

        @Test
        @DisplayName("findProjectsByStatus filtra per l'enum i ordena per nom")
        void projectsByStatus() {
            List<String> actius = Manager.findProjectsByStatus(ProjectStatus.ACTIU).stream()
                    .map(Project::getName).collect(Collectors.toList());
            assertEquals(List.of("App", "Web"), actius);
            assertEquals(1, Manager.findProjectsByStatus(ProjectStatus.COMPLETAT).size());
        }

        @Test
        @DisplayName("countEmployeesPerProject compta (també els zeros) i ordena de més a menys")
        void headcount() {
            List<ProjectHeadcount> result = Manager.countEmployeesPerProject();

            assertEquals(List.of(
                    new ProjectHeadcount("App", 3L),
                    new ProjectHeadcount("Intranet", 1L),
                    new ProjectHeadcount("Web", 1L),
                    new ProjectHeadcount("Arxiu", 0L)),
                result);
        }
    }

    @Nested
    @DisplayName("JOIN FETCH, LAZY i problema N+1")
    class FetchStrategies {

        @Test
        @DisplayName("findAll NO carrega les col·leccions LAZY")
        void findAllIsLazy() {
            List<Employee> employees = Manager.findAll(Employee.class);

            assertEquals(4, employees.size());
            assertTrue(employees.stream().noneMatch(e -> Hibernate.isInitialized(e.getProjects())));
        }

        @Test
        @DisplayName("findAllEmployeesWithProjects carrega els projectes i no repeteix empleats")
        void employeesWithProjects() {
            List<Employee> employees = Manager.findAllEmployeesWithProjects();

            assertEquals(4, employees.size(), "Sense duplicats encara que l'Anna tingui 2 projectes");
            assertTrue(employees.stream().allMatch(e -> Hibernate.isInitialized(e.getProjects())));
            assertEquals(2, employees.get(0).getProjects().size(), "Anna: Web i App");
            assertTrue(employees.get(3).getProjects().isEmpty(), "Joan: cap projecte (LEFT JOIN)");
        }

        @Test
        @DisplayName("findAllProjectsWithEmployees inclou els projectes sense empleats")
        void projectsWithEmployees() {
            List<Project> projects = Manager.findAllProjectsWithEmployees();

            assertEquals(4, projects.size());
            assertEquals(3, projects.get(1).getEmployees().size(), "App: Anna, Pau i Laia");
            assertTrue(projects.get(3).getEmployees().isEmpty(), "Arxiu no té empleats");
        }

        @Test
        @DisplayName("JOIN FETCH: una sola consulta SQL per llegir empleats i projectes")
        void joinFetchIsOneQuery() {
            List<Employee> employees = Manager.findAllEmployeesWithProjects();
            employees.forEach(e -> e.getProjects().size());

            assertEquals(1, statistics().getPrepareStatementCount());
        }

        @Test
        @DisplayName("Sense JOIN FETCH: 1 consulta per la llista + 1 per cada empleat (N+1)")
        void nPlusOneProblem() {
            sessionFactory().inSession(session -> {
                List<Employee> employees = session.createQuery("FROM Employee", Employee.class).getResultList();
                employees.forEach(e -> e.getProjects().size()); // cada accés llança una consulta
            });

            assertEquals(1 + 4, statistics().getPrepareStatementCount());
        }

        @Test
        @DisplayName("getEmployeeWithEnrollmentsAndProjects carrega les dues col·leccions (i els cursos) sense duplicats")
        void twoCollections() {
            Employee e = Manager.getEmployeeWithEnrollmentsAndProjects(anna.getEmployeeId());

            assertTrue(Hibernate.isInitialized(e.getEnrollments()));
            assertTrue(Hibernate.isInitialized(e.getProjects()));
            assertEquals(3, e.getEnrollments().size());
            assertEquals(2, e.getProjects().size());
            assertTrue(e.getEnrollments().stream().allMatch(en -> Hibernate.isInitialized(en.getCourse())),
                "El JOIN FETCH en.course carrega també el curs de cada inscripció");
            assertEquals(2, statistics().getPrepareStatementCount(), "Dues consultes, no un producte cartesià");
        }

        @Test
        @DisplayName("getEmployeeWithEnrollmentsAndProjects d'un id inexistent retorna null")
        void twoCollectionsNotFound() {
            assertNull(Manager.getEmployeeWithEnrollmentsAndProjects(9999L));
        }
    }
}
