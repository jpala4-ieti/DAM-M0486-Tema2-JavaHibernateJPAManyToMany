package com.project.dao;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.hibernate.Hibernate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.project.domain.Employee;
import com.project.domain.Project;
import com.project.domain.ProjectStatus;
import com.project.support.DatabaseTestBase;

/**
 * Tests de les consultes HQL.
 *
 * Dades de partida (es creen abans de cada test):
 *   Anna  -> Web, App          (2 emails)
 *   Pau   -> App                (1 telèfon)
 *   Laia  -> App, Intranet      (1 email)
 *   Joan  -> (cap projecte)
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

        Manager.addContactToEmployee(anna.getEmployeeId(), "EMAIL", "anna@empresa.cat", null);
        Manager.addContactToEmployee(anna.getEmployeeId(), "EMAIL", "anna@gmail.com", null);
        Manager.addContactToEmployee(pau.getEmployeeId(), "PHONE", "600000000", null);
        Manager.addContactToEmployee(laia.getEmployeeId(), "EMAIL", "laia@empresa.cat", null);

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
        @DisplayName("findEmployeesByContactType no repeteix empleats amb dos contactes del mateix tipus (DISTINCT)")
        void employeesByContactType() {
            assertEquals(List.of("Anna Roig", "Laia Puig"), names(Manager.findEmployeesByContactType("EMAIL")));
            assertEquals(List.of("Pau Mas"), names(Manager.findEmployeesByContactType("PHONE")));
            assertTrue(Manager.findEmployeesByContactType("FAX").isEmpty());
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
        @DisplayName("getEmployeeWithContactsAndProjects carrega les dues col·leccions sense duplicats")
        void twoCollections() {
            Employee e = Manager.getEmployeeWithContactsAndProjects(anna.getEmployeeId());

            assertTrue(Hibernate.isInitialized(e.getContacts()));
            assertTrue(Hibernate.isInitialized(e.getProjects()));
            assertEquals(2, e.getContacts().size());
            assertEquals(2, e.getProjects().size());
            assertEquals(2, statistics().getPrepareStatementCount(), "Dues consultes, no un producte cartesià");
        }

        @Test
        @DisplayName("getEmployeeWithContactsAndProjects d'un id inexistent retorna null")
        void twoCollectionsNotFound() {
            assertNull(Manager.getEmployeeWithContactsAndProjects(9999L));
        }
    }
}
