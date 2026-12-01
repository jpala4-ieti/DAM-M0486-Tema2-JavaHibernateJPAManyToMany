package com.project.dao;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.project.domain.Employee;
import com.project.domain.Project;
import com.project.domain.ProjectStatus;
import com.project.support.DatabaseTestBase;

/**
 * Comprova l'ESQUEMA que genera Hibernate a partir de les anotacions JPA.
 * Es consulta el catàleg de SQLite (sqlite_master i PRAGMA table_info).
 */
@DisplayName("Esquema generat per Hibernate")
class SchemaTest extends DatabaseTestBase {

    private static List<String> tables() {
        return sessionFactory().fromSession(session ->
            session.createNativeQuery(
                    "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' ORDER BY name",
                    String.class)
                .getResultList());
    }

    private static List<String> columns(String table) {
        return sessionFactory().fromSession(session ->
            session.createNativeQuery("SELECT name FROM pragma_table_info('" + table + "') ORDER BY name", String.class)
                .getResultList());
    }

    @Test
    @DisplayName("Es creen les tres taules d'entitats i la taula pont")
    void tablesExist() {
        assertEquals(List.of("contacts", "employee_project", "employees", "projects"), tables());
    }

    @Test
    @DisplayName("La taula pont només té les dues claus foranes (@JoinTable)")
    void joinTableColumns() {
        assertEquals(List.of("employee_id", "project_id"), columns("employee_project"));
    }

    @Test
    @DisplayName("La clau forana de la relació 1:N és a la taula contacts (@JoinColumn)")
    void contactsHasForeignKeyColumn() {
        assertTrue(columns("contacts").contains("employee_id"));
        assertFalse(columns("employees").contains("contact_id"), "El costat invers no té columna");
    }

    @Test
    @DisplayName("Les col·leccions no generen columnes: projects i employees no tenen columnes de relació")
    void collectionsDoNotCreateColumns() {
        assertEquals(List.of("employeeId", "firstName", "lastName", "salary"), columns("employees"));
        assertEquals(List.of("description", "name", "projectId", "status"), columns("projects"));
    }

    @Test
    @DisplayName("La clau primària és autoincremental (column_ordering_strategy=legacy amb SQLite)")
    void primaryKeyIsGenerated() {
        Employee a = Manager.addEmployee("Anna", "Roig", 30000);
        Employee b = Manager.addEmployee("Pau", "Mas", 31000);

        assertNotNull(a.getEmployeeId(), "Sense 'legacy', amb camps int la clau es desaria a NULL");
        assertNotNull(b.getEmployeeId());
        assertNotEquals(a.getEmployeeId(), b.getEmployeeId());
        assertNotNull(Manager.findById(Employee.class, a.getEmployeeId()), "find() ha de trobar l'entitat per id");
    }

    @Test
    @DisplayName("@Enumerated(STRING) desa el nom de l'estat, no la seva posició")
    void enumIsStoredAsText() {
        Project p = Manager.addProject("Web", null, ProjectStatus.COMPLETAT);

        String stored = sessionFactory().fromSession(session ->
            session.createNativeQuery("SELECT status FROM projects WHERE projectId = :id", String.class)
                .setParameter("id", p.getProjectId())
                .getSingleResult());

        assertEquals("COMPLETAT", stored);
    }

    @Test
    @DisplayName("El nom del projecte és UNIQUE: un duplicat llança excepció i no es desa")
    void projectNameIsUnique() {
        Manager.addProject("Web", null, ProjectStatus.ACTIU);

        assertThrows(RuntimeException.class, () -> Manager.addProject("Web", "repetit", ProjectStatus.PLANIFICAT));

        assertEquals(1, countRows("projects"));
    }
}
