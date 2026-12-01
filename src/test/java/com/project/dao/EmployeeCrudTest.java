package com.project.dao;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.util.List;

import org.hibernate.LazyInitializationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.project.domain.Course;
import com.project.domain.Employee;
import com.project.domain.Project;
import com.project.domain.ProjectStatus;
import com.project.support.DatabaseTestBase;

@DisplayName("CRUD d'empleats")
class EmployeeCrudTest extends DatabaseTestBase {

    @Test
    @DisplayName("addEmployee desa l'empleat i li assigna un id")
    void createEmployee() {
        Employee e = Manager.addEmployee("Anna", "Roig", 30000);

        assertNotNull(e.getEmployeeId());
        assertEquals("Anna", e.getFirstName());
        assertEquals("Roig", e.getLastName());
        assertEquals(30000, e.getSalary());
        assertEquals(1, countRows("employees"));
    }

    @Test
    @DisplayName("findById recupera les dades desades")
    void findById() {
        Employee created = Manager.addEmployee("Anna", "Roig", 30000);

        Employee found = Manager.findById(Employee.class, created.getEmployeeId());

        assertNotNull(found);
        assertNotSame(created, found, "És un objecte nou carregat des de la BBDD");
        assertEquals(created, found, "equals per id: és la mateixa entitat");
        assertEquals("Anna Roig", found.getFullName());
    }

    @Test
    @DisplayName("findById d'un id inexistent retorna null")
    void findByIdNotFound() {
        assertNull(Manager.findById(Employee.class, 9999L));
    }

    @Test
    @DisplayName("updateEmployee modifica les dades (dirty checking)")
    void updateEmployee() {
        Employee e = Manager.addEmployee("Anna", "Roig", 30000);

        boolean updated = Manager.updateEmployee(e.getEmployeeId(), "Anna Maria", "Roig i Pla", 32500);

        assertTrue(updated);
        Employee reloaded = Manager.findById(Employee.class, e.getEmployeeId());
        assertEquals("Anna Maria", reloaded.getFirstName());
        assertEquals("Roig i Pla", reloaded.getLastName());
        assertEquals(32500, reloaded.getSalary());
    }

    @Test
    @DisplayName("updateEmployee d'un id inexistent retorna false i no crea res")
    void updateEmployeeNotFound() {
        assertFalse(Manager.updateEmployee(9999L, "X", "Y", 1));
        assertEquals(0, countRows("employees"));
    }

    @Test
    @DisplayName("findAll retorna tots els empleats")
    void findAll() {
        Manager.addEmployee("Anna", "Roig", 30000);
        Manager.addEmployee("Pau", "Mas", 31000);
        Manager.addEmployee("Laia", "Puig", 32000);

        List<Employee> all = Manager.findAll(Employee.class);

        assertEquals(3, all.size());
    }

    @Test
    @DisplayName("deleteEmployee esborra l'empleat; amb un id inexistent retorna false")
    void deleteEmployee() {
        Employee e = Manager.addEmployee("Anna", "Roig", 30000);

        assertTrue(Manager.deleteEmployee(e.getEmployeeId()));
        assertFalse(Manager.deleteEmployee(e.getEmployeeId()), "Ja no existeix");
        assertNull(Manager.findById(Employee.class, e.getEmployeeId()));
    }

    @Test
    @DisplayName("Esborrar un empleat esborra les seves inscripcions (CascadeType.ALL) però no els cursos")
    void deleteEmployeeCascadesEnrollments() {
        Employee anna = Manager.addEmployee("Anna", "Roig", 30000);
        Employee pau = Manager.addEmployee("Pau", "Mas", 31000);
        Course java = Manager.addCourse("Java 21", 20, 5);
        Course scrum = Manager.addCourse("Scrum", 10, 5);
        LocalDate date = LocalDate.of(2026, 9, 14);
        Manager.enrollEmployee(anna.getEmployeeId(), java.getCourseId(), date);
        Manager.enrollEmployee(anna.getEmployeeId(), scrum.getCourseId(), date);
        Manager.enrollEmployee(pau.getEmployeeId(), java.getCourseId(), date);

        Manager.deleteEmployee(anna.getEmployeeId());

        assertEquals(1, countRows("enrollments"), "Només queda la inscripció d'en Pau");
        assertEquals(2, countRows("courses"));
    }

    @Test
    @DisplayName("Esborrar un empleat esborra les seves files de la taula pont però NO els projectes")
    void deleteEmployeeKeepsProjects() {
        Employee anna = Manager.addEmployee("Anna", "Roig", 30000);
        Project web = Manager.addProject("Web", null, ProjectStatus.ACTIU);
        Project app = Manager.addProject("App", null, ProjectStatus.ACTIU);
        Manager.assignEmployeeToProject(anna.getEmployeeId(), web.getProjectId());
        Manager.assignEmployeeToProject(anna.getEmployeeId(), app.getProjectId());

        Manager.deleteEmployee(anna.getEmployeeId());

        assertEquals(0, countRows("employee_project"), "Employee és el propietari: Hibernate neteja la taula pont");
        assertEquals(2, countRows("projects"), "Sense CascadeType.REMOVE els projectes es mantenen");
    }

    @Test
    @DisplayName("Les col·leccions LAZY no es poden llegir fora de la sessió (LazyInitializationException)")
    void lazyCollectionOutsideSession() {
        Employee anna = Manager.addEmployee("Anna", "Roig", 30000);
        Project web = Manager.addProject("Web", null, ProjectStatus.ACTIU);
        Manager.assignEmployeeToProject(anna.getEmployeeId(), web.getProjectId());

        // findById no carrega els projectes i la sessió ja s'ha tancat
        Employee detached = Manager.findById(Employee.class, anna.getEmployeeId());
        assertThrows(LazyInitializationException.class, () -> detached.getProjects().size());

        // Solució: carregar la relació a la consulta amb JOIN FETCH
        Employee withProjects = Manager.getEmployeeWithProjects(anna.getEmployeeId());
        assertEquals(1, withProjects.getProjects().size());
    }
}
