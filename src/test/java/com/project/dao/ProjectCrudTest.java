package com.project.dao;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.project.domain.Employee;
import com.project.domain.Project;
import com.project.domain.ProjectStatus;
import com.project.support.DatabaseTestBase;

@DisplayName("CRUD de projectes")
class ProjectCrudTest extends DatabaseTestBase {

    @Test
    @DisplayName("addProject desa el projecte amb el seu estat")
    void createProject() {
        Project p = Manager.addProject("Web", "Web corporativa", ProjectStatus.PLANIFICAT);

        Project reloaded = Manager.findById(Project.class, p.getProjectId());

        assertNotNull(p.getProjectId());
        assertEquals("Web", reloaded.getName());
        assertEquals("Web corporativa", reloaded.getDescription());
        assertEquals(ProjectStatus.PLANIFICAT, reloaded.getStatus());
    }

    @Test
    @DisplayName("updateProject modifica nom, descripció i estat")
    void updateProject() {
        Project p = Manager.addProject("Web", null, ProjectStatus.PLANIFICAT);

        assertTrue(Manager.updateProject(p.getProjectId(), "Web 2.0", "Renovada", ProjectStatus.ACTIU));

        Project reloaded = Manager.findById(Project.class, p.getProjectId());
        assertEquals("Web 2.0", reloaded.getName());
        assertEquals("Renovada", reloaded.getDescription());
        assertEquals(ProjectStatus.ACTIU, reloaded.getStatus());
    }

    @Test
    @DisplayName("updateProject d'un id inexistent retorna false")
    void updateProjectNotFound() {
        assertFalse(Manager.updateProject(9999L, "X", null, ProjectStatus.ACTIU));
    }

    @Test
    @DisplayName("Canviar el nom d'un projecte no afecta les assignacions (la relació va per id)")
    void renameKeepsAssignments() {
        Employee anna = Manager.addEmployee("Anna", "Roig", 30000);
        Project p = Manager.addProject("Web", null, ProjectStatus.ACTIU);
        Manager.assignEmployeeToProject(anna.getEmployeeId(), p.getProjectId());

        Manager.updateProject(p.getProjectId(), "Web 2.0", null, ProjectStatus.ACTIU);

        assertTrue(linkExists(anna.getEmployeeId(), p.getProjectId()));
        assertEquals(1, Manager.findEmployeesByProjectName("Web 2.0").size());
    }

    @Test
    @DisplayName("Esborrar un projecte sense empleats")
    void deleteProjectWithoutEmployees() {
        Project p = Manager.addProject("Web", null, ProjectStatus.ACTIU);

        assertTrue(Manager.deleteProject(p.getProjectId()));
        assertEquals(0, countRows("projects"));
    }

    @Test
    @DisplayName("Esborrar un projecte amb empleats: es desvincula, no queden files òrfenes i els empleats es mantenen")
    void deleteProjectWithEmployees() {
        Employee anna = Manager.addEmployee("Anna", "Roig", 30000);
        Employee pau = Manager.addEmployee("Pau", "Mas", 31000);
        Project web = Manager.addProject("Web", null, ProjectStatus.ACTIU);
        Project app = Manager.addProject("App", null, ProjectStatus.ACTIU);
        Manager.assignEmployeeToProject(anna.getEmployeeId(), web.getProjectId());
        Manager.assignEmployeeToProject(pau.getEmployeeId(), web.getProjectId());
        Manager.assignEmployeeToProject(pau.getEmployeeId(), app.getProjectId());

        assertTrue(Manager.deleteProject(web.getProjectId()));

        assertEquals(0, linksOfProject(web.getProjectId()), "Project és el costat invers: cal desvincular-lo abans");
        assertEquals(1, countRows("employee_project"), "Es manté la fila Pau - App");
        assertEquals(2, countRows("employees"), "Els empleats no s'esborren");
        assertTrue(linkExists(pau.getEmployeeId(), app.getProjectId()));
    }

    @Test
    @DisplayName("deleteProject d'un id inexistent retorna false")
    void deleteProjectNotFound() {
        assertFalse(Manager.deleteProject(9999L));
    }

    @Test
    @DisplayName("getProjectWithEmployees retorna els empleats carregats (usables fora de la sessió)")
    void projectWithEmployees() {
        Employee anna = Manager.addEmployee("Anna", "Roig", 30000);
        Employee pau = Manager.addEmployee("Pau", "Mas", 31000);
        Project web = Manager.addProject("Web", null, ProjectStatus.ACTIU);
        Manager.assignEmployeeToProject(anna.getEmployeeId(), web.getProjectId());
        Manager.assignEmployeeToProject(pau.getEmployeeId(), web.getProjectId());

        Project loaded = Manager.getProjectWithEmployees(web.getProjectId());

        assertEquals(2, loaded.getEmployees().size());
        assertTrue(loaded.getEmployees().contains(anna));
        assertTrue(loaded.getEmployees().contains(pau));
    }

    @Test
    @DisplayName("getProjectWithEmployees d'un id inexistent retorna null")
    void projectWithEmployeesNotFound() {
        assertNull(Manager.getProjectWithEmployees(9999L));
    }

    @Test
    @DisplayName("findAll retorna tots els projectes")
    void findAllProjects() {
        Manager.addProject("Web", null, ProjectStatus.ACTIU);
        Manager.addProject("App", null, ProjectStatus.PLANIFICAT);

        List<Project> all = Manager.findAll(Project.class);

        assertEquals(2, all.size());
    }
}
