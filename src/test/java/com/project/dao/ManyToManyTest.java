package com.project.dao;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.project.domain.Employee;
import com.project.domain.Project;
import com.project.domain.ProjectStatus;
import com.project.support.DatabaseTestBase;

/**
 * Tests de la relació MANY-TO-MANY Employee <-> Project.
 *
 * Es comprova sempre la TAULA PONT (employee_project) amb SQL natiu:
 * és la prova de què ha desat realment Hibernate.
 */
@DisplayName("Relació N:M Employee <-> Project")
class ManyToManyTest extends DatabaseTestBase {

    private Employee anna;
    private Employee pau;
    private Project web;
    private Project app;
    private Project intranet;

    @BeforeEach
    void createData() {
        anna = Manager.addEmployee("Anna", "Roig", 30000);
        pau = Manager.addEmployee("Pau", "Mas", 31000);
        web = Manager.addProject("Web", null, ProjectStatus.ACTIU);
        app = Manager.addProject("App", null, ProjectStatus.ACTIU);
        intranet = Manager.addProject("Intranet", null, ProjectStatus.PLANIFICAT);
    }

    @Nested
    @DisplayName("Assignar (assignEmployeeToProject)")
    class Assign {

        @Test
        @DisplayName("Crea una fila a la taula pont i la relació es veu des dels dos costats")
        void assignCreatesLink() {
            assertTrue(Manager.assignEmployeeToProject(anna.getEmployeeId(), web.getProjectId()));

            assertTrue(linkExists(anna.getEmployeeId(), web.getProjectId()));
            assertTrue(Manager.getEmployeeWithProjects(anna.getEmployeeId()).getProjects().contains(web));
            assertTrue(Manager.getProjectWithEmployees(web.getProjectId()).getEmployees().contains(anna));
        }

        @Test
        @DisplayName("Assignar dues vegades no duplica la fila i la segona retorna false")
        void assignTwice() {
            Manager.assignEmployeeToProject(anna.getEmployeeId(), web.getProjectId());

            assertFalse(Manager.assignEmployeeToProject(anna.getEmployeeId(), web.getProjectId()));

            assertEquals(1, countRows("employee_project"));
        }

        @Test
        @DisplayName("Un empleat pot tenir diversos projectes")
        void employeeWithSeveralProjects() {
            Manager.assignEmployeeToProject(anna.getEmployeeId(), web.getProjectId());
            Manager.assignEmployeeToProject(anna.getEmployeeId(), app.getProjectId());
            Manager.assignEmployeeToProject(anna.getEmployeeId(), intranet.getProjectId());

            assertEquals(3, linksOfEmployee(anna.getEmployeeId()));
            assertEquals(Set.of(web, app, intranet), Manager.getEmployeeWithProjects(anna.getEmployeeId()).getProjects());
        }

        @Test
        @DisplayName("Un projecte pot tenir diversos empleats")
        void projectWithSeveralEmployees() {
            Manager.assignEmployeeToProject(anna.getEmployeeId(), web.getProjectId());
            Manager.assignEmployeeToProject(pau.getEmployeeId(), web.getProjectId());

            assertEquals(2, linksOfProject(web.getProjectId()));
            assertEquals(Set.of(anna, pau), Manager.getProjectWithEmployees(web.getProjectId()).getEmployees());
        }

        @Test
        @DisplayName("Assignar un projecte inexistent llança IllegalArgumentException")
        void assignMissingProject() {
            assertThrows(IllegalArgumentException.class,
                () -> Manager.assignEmployeeToProject(anna.getEmployeeId(), 9999L));
            assertEquals(0, countRows("employee_project"));
        }

        @Test
        @DisplayName("Assignar a un empleat inexistent llança IllegalArgumentException")
        void assignMissingEmployee() {
            assertThrows(IllegalArgumentException.class,
                () -> Manager.assignEmployeeToProject(9999L, web.getProjectId()));
            assertEquals(0, countRows("employee_project"));
        }
    }

    @Nested
    @DisplayName("Desassignar (unassignEmployeeFromProject)")
    class Unassign {

        @Test
        @DisplayName("Esborra només la fila de la taula pont; empleat i projecte continuen existint")
        void unassignRemovesOnlyTheLink() {
            Manager.assignEmployeeToProject(anna.getEmployeeId(), web.getProjectId());
            Manager.assignEmployeeToProject(anna.getEmployeeId(), app.getProjectId());

            assertTrue(Manager.unassignEmployeeFromProject(anna.getEmployeeId(), web.getProjectId()));

            assertFalse(linkExists(anna.getEmployeeId(), web.getProjectId()));
            assertTrue(linkExists(anna.getEmployeeId(), app.getProjectId()));
            assertNotNull(Manager.findById(Employee.class, anna.getEmployeeId()));
            assertNotNull(Manager.findById(Project.class, web.getProjectId()));
        }

        @Test
        @DisplayName("Desassignar un projecte que no tenia retorna false")
        void unassignNotAssigned() {
            assertFalse(Manager.unassignEmployeeFromProject(anna.getEmployeeId(), web.getProjectId()));
        }
    }

    @Nested
    @DisplayName("Substituir el conjunt (updateEmployeeProjects)")
    class UpdateProjects {

        @Test
        @DisplayName("Deixa l'empleat exactament amb els projectes indicats")
        void replacesProjects() {
            Manager.updateEmployeeProjects(anna.getEmployeeId(), Set.of(web, app));

            Manager.updateEmployeeProjects(anna.getEmployeeId(), Set.of(app, intranet));

            assertFalse(linkExists(anna.getEmployeeId(), web.getProjectId()), "Web s'ha tret");
            assertTrue(linkExists(anna.getEmployeeId(), app.getProjectId()), "App es manté");
            assertTrue(linkExists(anna.getEmployeeId(), intranet.getProjectId()), "Intranet s'ha afegit");
            assertEquals(2, linksOfEmployee(anna.getEmployeeId()));
        }

        @Test
        @DisplayName("Amb un conjunt buit o null l'empleat es queda sense projectes")
        void emptyOrNullClears() {
            Manager.updateEmployeeProjects(anna.getEmployeeId(), Set.of(web, app));
            Manager.updateEmployeeProjects(anna.getEmployeeId(), Set.of());
            assertEquals(0, linksOfEmployee(anna.getEmployeeId()));

            Manager.updateEmployeeProjects(anna.getEmployeeId(), Set.of(web));
            Manager.updateEmployeeProjects(anna.getEmployeeId(), null);
            assertEquals(0, linksOfEmployee(anna.getEmployeeId()));
        }

        @Test
        @DisplayName("Repetir la mateixa operació no crea files duplicades")
        void idempotent() {
            Manager.updateEmployeeProjects(anna.getEmployeeId(), Set.of(web, app));
            Manager.updateEmployeeProjects(anna.getEmployeeId(), Set.of(web, app));

            assertEquals(2, countRows("employee_project"));
        }

        @Test
        @DisplayName("No afecta els projectes dels altres empleats")
        void doesNotAffectOthers() {
            Manager.updateEmployeeProjects(pau.getEmployeeId(), Set.of(web, app));

            Manager.updateEmployeeProjects(anna.getEmployeeId(), Set.of(web));
            Manager.updateEmployeeProjects(anna.getEmployeeId(), Set.of());

            assertEquals(2, linksOfEmployee(pau.getEmployeeId()));
        }

        @Test
        @DisplayName("Un projecte nou (sense id) es desa sol gràcies a CascadeType.PERSIST")
        void cascadePersistNewProject() {
            Project nou = new Project("Data Lake", "Plataforma de dades", ProjectStatus.PLANIFICAT);

            Manager.updateEmployeeProjects(anna.getEmployeeId(), Set.of(nou));

            assertEquals(4, countRows("projects"));
            Employee reloaded = Manager.getEmployeeWithProjects(anna.getEmployeeId());
            Project saved = reloaded.getProjects().iterator().next();
            assertNotNull(saved.getProjectId());
            assertEquals("Data Lake", saved.getName());
        }

        @Test
        @DisplayName("Accepta projectes carregats en una altra sessió (detached)")
        void acceptsDetachedProjects() {
            Project detached = Manager.findById(Project.class, web.getProjectId());
            Set<Project> projects = new HashSet<>();
            projects.add(detached);

            assertDoesNotThrow(() -> Manager.updateEmployeeProjects(anna.getEmployeeId(), projects));

            assertTrue(linkExists(anna.getEmployeeId(), web.getProjectId()));
            assertEquals(3, countRows("projects"), "No s'ha creat cap còpia del projecte");
        }

        @Test
        @DisplayName("Un id de projecte inexistent fa ROLLBACK: l'empleat queda com estava")
        void rollbackOnInvalidProject() {
            Manager.updateEmployeeProjects(anna.getEmployeeId(), Set.of(web, app));
            Project ghost = new Project("Fantasma", null, ProjectStatus.ACTIU);
            ghost.setProjectId(9999L);

            // El PAS 1 ja hauria tret Web i App abans de trobar l'error al PAS 2
            assertThrows(IllegalArgumentException.class,
                () -> Manager.updateEmployeeProjects(anna.getEmployeeId(), Set.of(intranet, ghost)));

            assertTrue(linkExists(anna.getEmployeeId(), web.getProjectId()));
            assertTrue(linkExists(anna.getEmployeeId(), app.getProjectId()));
            assertFalse(linkExists(anna.getEmployeeId(), intranet.getProjectId()));
        }
    }

    @Nested
    @DisplayName("Costat propietari vs costat invers")
    class OwnerVsInverse {

        @Test
        @DisplayName("Modificar NOMÉS el costat invers (Project.employees) NO es desa")
        void inverseSideOnlyIsIgnored() {
            sessionFactory().inTransaction(session -> {
                Employee e = session.find(Employee.class, anna.getEmployeeId());
                Project p = session.find(Project.class, web.getProjectId());
                p.getEmployees().add(e); // MALAMENT: sense mètode d'ajuda i pel costat invers
            });

            assertFalse(linkExists(anna.getEmployeeId(), web.getProjectId()),
                "Hibernate només mira el costat propietari (Employee.projects)");
        }

        @Test
        @DisplayName("Modificar el costat propietari (Employee.projects) sí que es desa")
        void ownerSideIsPersisted() {
            sessionFactory().inTransaction(session -> {
                Employee e = session.find(Employee.class, anna.getEmployeeId());
                Project p = session.find(Project.class, web.getProjectId());
                e.getProjects().add(p); // es desa, però en memòria p.getEmployees() queda desfasat
            });

            assertTrue(linkExists(anna.getEmployeeId(), web.getProjectId()));
        }

        @Test
        @DisplayName("El mètode d'ajuda del costat invers (Project.addEmployee) sí que es desa perquè delega")
        void inverseHelperDelegatesToOwner() {
            sessionFactory().inTransaction(session -> {
                Employee e = session.find(Employee.class, anna.getEmployeeId());
                Project p = session.find(Project.class, web.getProjectId());
                p.addEmployee(e);
            });

            assertTrue(linkExists(anna.getEmployeeId(), web.getProjectId()));
        }
    }

    @Nested
    @DisplayName("Cascades")
    class Cascades {

        @Test
        @DisplayName("Esborrar un empleat no esborra els projectes ni els altres empleats")
        void deleteEmployeeKeepsProjects() {
            Manager.updateEmployeeProjects(anna.getEmployeeId(), Set.of(web, app));
            Manager.updateEmployeeProjects(pau.getEmployeeId(), Set.of(web));

            Manager.deleteEmployee(anna.getEmployeeId());

            assertEquals(3, countRows("projects"));
            assertEquals(1, countRows("employee_project"));
            assertTrue(linkExists(pau.getEmployeeId(), web.getProjectId()));
        }

        @Test
        @DisplayName("Esborrar un projecte no esborra els empleats")
        void deleteProjectKeepsEmployees() {
            Manager.updateEmployeeProjects(anna.getEmployeeId(), Set.of(web));

            Manager.deleteProject(web.getProjectId());

            assertEquals(2, countRows("employees"));
            assertEquals(0, countRows("employee_project"));
        }
    }
}
