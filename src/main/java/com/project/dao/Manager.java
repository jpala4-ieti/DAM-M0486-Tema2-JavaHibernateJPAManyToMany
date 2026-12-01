package com.project.dao;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;

import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.Transaction;
import org.hibernate.cfg.Configuration;

import com.project.domain.Contact;
import com.project.domain.Employee;
import com.project.domain.Project;
import com.project.domain.ProjectStatus;

/**
 * Classe MANAGER: Patró DAO (Data Access Object)
 * Centralitza totes les operacions amb la base de dades.
 * Gestiona el cicle de vida de les sessions Hibernate.
 *
 * El mapeig es fa amb anotacions de JPA (jakarta.persistence) i es treballa
 * amb l'API nativa de Hibernate: SessionFactory i Session, que a JPA
 * s'anomenen EntityManagerFactory i EntityManager.
 *
 * CRITERI D'ERRORS:
 * - update / delete d'un id que no existeix: retornen false (no és un error greu).
 * - Crear una relació amb una entitat que no existeix: IllegalArgumentException.
 *   L'excepció surt de fromTransaction/inTransaction, que fa ROLLBACK de tot el que
 *   s'hagués fet dins la mateixa transacció.
 */
public class Manager {

    // SESSIONFACTORY: Objecte pesat que es crea UNA SOLA VEGADA.
    // Guarda el mapa classe <-> taula i la connexió, i fabrica les sessions.
    private static SessionFactory factory;

    // ═══════════════════════════════════════════════════════════════════
    // INICIALITZACIÓ DE HIBERNATE
    // ═══════════════════════════════════════════════════════════════════

    // Configuration llegeix automàticament el fitxer hibernate.properties del classpath.
    public static void createSessionFactory() {
        factory = newConfiguration().buildSessionFactory();
    }

    // Variant per fer servir un altre fitxer de propietats (per exemple hibernate-mysql.properties).
    // Les seves propietats s'afegeixen a les de hibernate.properties i les sobreescriuen.
    public static void createSessionFactory(String propertiesFileName) {
        Properties properties = new Properties();
        try (InputStream input = Manager.class.getClassLoader().getResourceAsStream(propertiesFileName)) {
            if (input == null) {
                throw new IllegalArgumentException("No s'ha pogut trobar " + propertiesFileName);
            }
            properties.load(input);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        factory = newConfiguration().addProperties(properties).buildSessionFactory();
    }

    // Amb anotacions JPA cal indicar a Hibernate quines classes són entitats.
    // Si s'afegeix una entitat nova i no es registra aquí: "Unknown entity".
    private static Configuration newConfiguration() {
        return new Configuration()
                .addAnnotatedClass(Employee.class)
                .addAnnotatedClass(Contact.class)
                .addAnnotatedClass(Project.class);
    }

    // Accés a la SessionFactory: els tests la fan servir per comprovar la BBDD
    // directament (taula pont, estadístiques...) sense passar pel Manager.
    public static SessionFactory getSessionFactory() {
        return factory;
    }

    public static void close() {
        if (factory != null && factory.isOpen()) factory.close();
    }

    // ═══════════════════════════════════════════════════════════════════
    // CRUD - CREATE (Creació d'entitats)
    // ═══════════════════════════════════════════════════════════════════

    // Versió EXPLÍCITA, per veure totes les peces d'una transacció.
    public static Employee addEmployee(String firstName, String lastName, int salary) {
        // TRY-WITH-RESOURCES: la Session es tanca sola en acabar el bloc.
        try (Session session = factory.openSession()) {
            // TRANSACTION: agrupa les operacions. O es fan totes o no se'n fa cap.
            Transaction tx = session.beginTransaction();
            try {
                Employee employee = new Employee(firstName, lastName, salary);
                // PERSIST: Hibernate passa a gestionar l'objecte i li assigna un id.
                session.persist(employee);
                // COMMIT: aquí es confirmen els canvis a la BBDD.
                tx.commit();
                return employee;
            } catch (RuntimeException e) {
                // ROLLBACK: davant de qualsevol excepció es desfan els canvis.
                if (tx.isActive()) tx.rollback();
                throw e;
            }
        }
    }

    // Versió CURTA i equivalent: fromTransaction obre la sessió, fa commit
    // (o rollback si hi ha una excepció), la tanca i retorna el resultat.
    // La resta de mètodes fan servir aquesta forma (inTransaction si no retornen res).
    public static Project addProject(String name, String description, ProjectStatus status) {
        return factory.fromTransaction(session -> {
            Project project = new Project(name, description, status);
            session.persist(project);
            return project;
        });
    }

    // RELACIÓ 1:N: el contacte es crea a través de l'empleat.
    public static Contact addContactToEmployee(Long employeeId, String contactType, String value, String description) {
        return factory.fromTransaction(session -> {
            Employee employee = findOrThrow(session, Employee.class, employeeId);
            Contact contact = new Contact(contactType, value, description);
            // El mètode d'ajuda omple els dos costats. Gràcies al CASCADE (ALL) d'Employee.contacts,
            // el contacte es desa en fer commit sense cridar persist().
            employee.addContact(contact);
            // flush(): força l'INSERT ara, perquè el contacte que retornem ja tingui id.
            session.flush();
            return contact;
        });
    }

    // ═══════════════════════════════════════════════════════════════════
    // CRUD - UPDATE (Actualització d'entitats)
    // ═══════════════════════════════════════════════════════════════════

    public static boolean updateEmployee(Long employeeId, String firstName, String lastName, int salary) {
        return factory.fromTransaction(session -> {
            // FIND: Recupera l'entitat per ID. Retorna null si no existeix.
            Employee employee = session.find(Employee.class, employeeId);
            if (employee == null) return false;
            // DIRTY CHECKING: n'hi ha prou de modificar l'objecte. En fer commit,
            // Hibernate el compara amb com era quan el va carregar i genera l'UPDATE.
            // No cal cridar cap update() ni merge().
            employee.setFirstName(firstName);
            employee.setLastName(lastName);
            employee.setSalary(salary);
            return true;
        });
    }

    public static boolean updateProject(Long projectId, String name, String description, ProjectStatus status) {
        return factory.fromTransaction(session -> {
            Project project = session.find(Project.class, projectId);
            if (project == null) return false;
            project.setName(name);
            project.setDescription(description);
            project.setStatus(status);
            return true;
        });
    }

    public static boolean updateContact(Long contactId, String contactType, String value, String description) {
        return factory.fromTransaction(session -> {
            Contact contact = session.find(Contact.class, contactId);
            if (contact == null) return false;
            contact.setContactType(contactType);
            contact.setValue(value);
            contact.setDescription(description);
            return true;
        });
    }

    // ═══════════════════════════════════════════════════════════════════
    // RELACIÓ N:M - Assignar i desassignar empleats i projectes
    // ═══════════════════════════════════════════════════════════════════

    // Afegeix UN projecte a UN empleat. Retorna false si ja hi estava assignat.
    public static boolean assignEmployeeToProject(Long employeeId, Long projectId) {
        return factory.fromTransaction(session -> {
            Employee employee = findOrThrow(session, Employee.class, employeeId);
            Project project = findOrThrow(session, Project.class, projectId);
            if (employee.getProjects().contains(project)) return false;
            // Sempre pel mètode d'ajuda, que modifica el costat PROPIETARI (Employee.projects).
            // En fer commit Hibernate fa: INSERT INTO employee_project (employee_id, project_id) ...
            employee.addProject(project);
            return true;
        });
    }

    // Treu UN projecte a UN empleat. Retorna false si no hi estava assignat.
    // Només s'esborra la fila de la taula pont: l'empleat i el projecte continuen existint.
    public static boolean unassignEmployeeFromProject(Long employeeId, Long projectId) {
        return factory.fromTransaction(session -> {
            Employee employee = findOrThrow(session, Employee.class, employeeId);
            Project project = findOrThrow(session, Project.class, projectId);
            if (!employee.getProjects().contains(project)) return false;
            employee.removeProject(project);
            return true;
        });
    }

    // Deixa l'empleat EXACTAMENT amb els projectes del conjunt (com updateCart a l'exemple 1:N).
    // - Si projects és null o buit, l'empleat queda sense projectes.
    // - Un projecte sense id és NOU: es desa sol gràcies a CascadeType.PERSIST.
    // - Un projecte amb un id que no existeix llança IllegalArgumentException i
    //   la transacció fa ROLLBACK: l'empleat es queda com estava.
    public static void updateEmployeeProjects(Long employeeId, Set<Project> projects) {
        factory.inTransaction(session -> {
            Employee employee = findOrThrow(session, Employee.class, employeeId);

            // Còpia del conjunt rebut: pot ser la col·lecció d'un objecte carregat en una altra sessió.
            Set<Project> desired = (projects == null) ? new HashSet<>() : new HashSet<>(projects);

            // PAS 1: Treure els projectes que ja no hi són.
            // Es recorre una còpia per evitar ConcurrentModificationException.
            for (Project current : new HashSet<>(employee.getProjects())) {
                if (!desired.contains(current)) {
                    employee.removeProject(current);
                }
            }

            // PAS 2: Afegir els que falten.
            for (Project input : desired) {
                if (input.getProjectId() == null) {
                    // Projecte nou: CascadeType.PERSIST el desarà en fer commit.
                    employee.addProject(input);
                } else {
                    // Projecte existent: es recupera l'entitat gestionada per AQUESTA sessió.
                    // Mai s'afegeix directament l'objecte rebut (és d'una altra sessió, "detached").
                    Project managed = findOrThrow(session, Project.class, input.getProjectId());
                    if (!employee.getProjects().contains(managed)) {
                        employee.addProject(managed);
                    }
                }
            }
            // No cal merge(): el dirty checking detecta els canvis a la col·lecció.
        });
    }

    // ═══════════════════════════════════════════════════════════════════
    // CRUD - READ (Lectura d'entitats)
    // ═══════════════════════════════════════════════════════════════════

    // MÈTODE GENÈRIC: Funciona amb qualsevol classe Entity gràcies a <T>.
    // Retorna les entitats SENSE les col·leccions LAZY carregades.
    public static <T> List<T> findAll(Class<T> clazz) {
        // HQL (Hibernate Query Language): Similar a SQL però usa noms de classes Java.
        // Aquí es concatena el nom de la classe (no una dada de l'usuari), i la consulta és tipada.
        return factory.fromSession(session ->
            session.createQuery("FROM " + clazz.getName(), clazz).getResultList());
    }

    // FIND per id, sense relacions. Retorna null si no existeix.
    public static <T> T findById(Class<T> clazz, Long id) {
        return factory.fromSession(session -> session.find(clazz, id));
    }

    public static Employee getEmployeeWithProjects(Long employeeId) {
        // JOIN FETCH: carrega l'empleat i els seus projectes en UNA SOLA consulta SQL.
        // Com que projects és LAZY, sense això accedir a getProjects() fora de la sessió
        // llançaria LazyInitializationException.
        // Paràmetre amb nom (:id): mai es concatenen valors dins d'una consulta.
        return factory.fromSession(session ->
            session.createQuery(
                    "SELECT e FROM Employee e LEFT JOIN FETCH e.projects WHERE e.employeeId = :id",
                    Employee.class)
                .setParameter("id", employeeId)
                .uniqueResult());
    }

    public static Employee getEmployeeWithContactsAndProjects(Long employeeId) {
        // Dues col·leccions: millor DUES consultes dins la MATEIXA sessió que un sol JOIN FETCH doble.
        // Amb un sol SELECT es multiplicarien les files (contactes x projectes: producte cartesià).
        // La sessió garanteix que les dues consultes retornen el MATEIX objecte Employee,
        // de manera que al final té les dues col·leccions carregades.
        return factory.fromSession(session -> {
            Employee employee = session.createQuery(
                    "SELECT e FROM Employee e LEFT JOIN FETCH e.contacts WHERE e.employeeId = :id",
                    Employee.class)
                .setParameter("id", employeeId)
                .uniqueResult();
            if (employee == null) return null;
            session.createQuery(
                    "SELECT e FROM Employee e LEFT JOIN FETCH e.projects WHERE e.employeeId = :id",
                    Employee.class)
                .setParameter("id", employeeId)
                .uniqueResult();
            return employee;
        });
    }

    public static Project getProjectWithEmployees(Long projectId) {
        return factory.fromSession(session ->
            session.createQuery(
                    "SELECT p FROM Project p LEFT JOIN FETCH p.employees WHERE p.projectId = :id",
                    Project.class)
                .setParameter("id", projectId)
                .uniqueResult());
    }

    // Una sola consulta que ja porta els projectes de cada empleat (evita el problema N+1).
    // Des de Hibernate 6 no cal DISTINCT: els resultats d'un JOIN FETCH ja no surten repetits.
    public static List<Employee> findAllEmployeesWithProjects() {
        return factory.fromSession(session ->
            session.createQuery(
                    "SELECT e FROM Employee e LEFT JOIN FETCH e.projects ORDER BY e.employeeId",
                    Employee.class)
                .getResultList());
    }

    public static List<Project> findAllProjectsWithEmployees() {
        return factory.fromSession(session ->
            session.createQuery(
                    "SELECT p FROM Project p LEFT JOIN FETCH p.employees ORDER BY p.projectId",
                    Project.class)
                .getResultList());
    }

    // ═══════════════════════════════════════════════════════════════════
    // CONSULTES HQL
    // ═══════════════════════════════════════════════════════════════════

    // HQL aprofita la relació: "JOIN e.projects p" sense indicar la taula pont ni les claus.
    public static List<Employee> findEmployeesByProjectName(String projectName) {
        return factory.fromSession(session ->
            session.createQuery(
                    "SELECT e FROM Employee e JOIN e.projects p WHERE p.name = :name ORDER BY e.lastName, e.firstName",
                    Employee.class)
                .setParameter("name", projectName)
                .getResultList());
    }

    // JOIN normal (no FETCH): un empleat amb dos emails sortiria dues vegades. Per això DISTINCT.
    public static List<Employee> findEmployeesByContactType(String contactType) {
        return factory.fromSession(session ->
            session.createQuery(
                    "SELECT DISTINCT e FROM Employee e JOIN e.contacts c WHERE c.contactType = :type ORDER BY e.employeeId",
                    Employee.class)
                .setParameter("type", contactType)
                .getResultList());
    }

    public static List<Contact> findContactsByEmployeeAndType(Long employeeId, String contactType) {
        return factory.fromSession(session ->
            session.createQuery(
                    "SELECT c FROM Contact c WHERE c.employee.employeeId = :id AND c.contactType = :type ORDER BY c.contactId",
                    Contact.class)
                .setParameter("id", employeeId)
                .setParameter("type", contactType)
                .getResultList());
    }

    // Paràmetre de tipus enum: Hibernate el converteix al text que hi ha a la BBDD.
    public static List<Project> findProjectsByStatus(ProjectStatus status) {
        return factory.fromSession(session ->
            session.createQuery("FROM Project p WHERE p.status = :status ORDER BY p.name", Project.class)
                .setParameter("status", status)
                .getResultList());
    }

    // IS EMPTY: col·lecció sense elements (Hibernate genera un NOT EXISTS sobre la taula pont).
    public static List<Employee> findEmployeesWithoutProjects() {
        return factory.fromSession(session ->
            session.createQuery("FROM Employee e WHERE e.projects IS EMPTY ORDER BY e.employeeId", Employee.class)
                .getResultList());
    }

    // Companys: empleats que comparteixen com a mínim un projecte amb l'empleat indicat.
    // Es recorre la relació N:M en els dos sentits: empleat -> projectes -> empleats.
    public static List<Employee> findColleagues(Long employeeId) {
        return factory.fromSession(session ->
            session.createQuery(
                    "SELECT DISTINCT other FROM Employee e JOIN e.projects p JOIN p.employees other "
                  + "WHERE e.employeeId = :id AND other.employeeId <> :id ORDER BY other.employeeId",
                    Employee.class)
                .setParameter("id", employeeId)
                .getResultList());
    }

    // Agregació amb GROUP BY i construcció d'un DTO (record) amb "SELECT new".
    // LEFT JOIN: els projectes sense empleats també surten (amb 0).
    public static List<ProjectHeadcount> countEmployeesPerProject() {
        return factory.fromSession(session ->
            session.createQuery(
                    "SELECT new com.project.dao.ProjectHeadcount(p.name, COUNT(e)) "
                  + "FROM Project p LEFT JOIN p.employees e "
                  + "GROUP BY p.projectId, p.name ORDER BY COUNT(e) DESC, p.name",
                    ProjectHeadcount.class)
                .getResultList());
    }

    // ═══════════════════════════════════════════════════════════════════
    // CRUD - DELETE (Eliminació d'entitats)
    // ═══════════════════════════════════════════════════════════════════

    // Employee és el PROPIETARI de la relació N:M: en esborrar-lo, Hibernate esborra
    // automàticament les seves files de la taula pont. Els projectes NO s'esborren
    // (no hi ha CascadeType.REMOVE). Els contactes sí (CascadeType.ALL a la relació 1:N).
    public static boolean deleteEmployee(Long employeeId) {
        return factory.fromTransaction(session -> {
            Employee employee = session.find(Employee.class, employeeId);
            if (employee == null) return false;
            session.remove(employee);
            return true;
        });
    }

    // Project és el costat INVERS: Hibernate NO toca la taula pont en esborrar-lo.
    // Cal desvincular-lo abans de tots els empleats; si no, quedarien files òrfenes a
    // employee_project (o, amb claus foranes actives com a MySQL, l'esborrat fallaria).
    public static boolean deleteProject(Long projectId) {
        return factory.fromTransaction(session -> {
            Project project = session.find(Project.class, projectId);
            if (project == null) return false;
            project.removeAllEmployees();
            session.remove(project);
            return true;
        });
    }

    // orphanRemoval: n'hi ha prou de treure el contacte de la col·lecció per esborrar-lo.
    public static boolean removeContactFromEmployee(Long employeeId, Long contactId) {
        return factory.fromTransaction(session -> {
            Employee employee = findOrThrow(session, Employee.class, employeeId);
            Contact contact = session.find(Contact.class, contactId);
            if (contact == null || !employee.getContacts().contains(contact)) return false;
            employee.removeContact(contact);
            return true;
        });
    }

    // ═══════════════════════════════════════════════════════════════════
    // UTILITATS
    // ═══════════════════════════════════════════════════════════════════

    private static <T> T findOrThrow(Session session, Class<T> clazz, Long id) {
        T entity = (id == null) ? null : session.find(clazz, id);
        if (entity == null) {
            throw new IllegalArgumentException(clazz.getSimpleName() + " no trobat amb id: " + id);
        }
        return entity;
    }

    public static <T> String collectionToString(Collection<T> collection) {
        StringBuilder sb = new StringBuilder();
        for (T obj : collection) {
            sb.append(obj.toString()).append("\n");
        }
        return sb.toString();
    }
}
