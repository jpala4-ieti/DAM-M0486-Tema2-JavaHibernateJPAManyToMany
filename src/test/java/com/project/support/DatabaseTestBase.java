package com.project.support;

import java.io.File;
import java.util.List;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;

import com.project.dao.Manager;

/**
 * CLASSE BASE de tots els tests que fan servir la base de dades.
 *
 * CICLE DE VIDA:
 * - @BeforeAll  (un cop per classe de test): crea la SessionFactory. Amb hbm2ddl.auto=create
 *               les taules es tornen a crear, buides.
 * - @BeforeEach (abans de CADA test): buida totes les taules. Cada test comença de zero
 *               i no depèn de l'ordre d'execució ni del que hagin fet els altres tests.
 * - @AfterAll   (un cop per classe de test): tanca la SessionFactory.
 *
 * També ofereix mètodes per mirar la BBDD DIRECTAMENT amb SQL natiu. Així els tests no
 * es "creuen" el que diu el Manager: comproven què hi ha realment a les taules.
 */
public abstract class DatabaseTestBase {

    @BeforeAll
    protected static void startHibernate() {
        new File("data").mkdirs();
        // Llegeix src/test/resources/hibernate.properties (BBDD data/database-test.db)
        Manager.createSessionFactory();
    }

    @AfterAll
    protected static void stopHibernate() {
        Manager.close();
    }

    @BeforeEach
    protected void cleanDatabase() {
        // Ordre: primer les taules que tenen claus foranes (taula pont i inscripcions).
        sessionFactory().inTransaction(session -> {
            for (String table : List.of("employee_project", "enrollments", "employees", "projects", "courses")) {
                session.createNativeMutationQuery("DELETE FROM " + table).executeUpdate();
            }
        });
        statistics().clear();
    }

    // ═══════════════════════════════════════════════════════════════════
    // MÈTODES D'AJUDA PER COMPROVAR LA BBDD AMB SQL NATIU
    // ═══════════════════════════════════════════════════════════════════

    protected static SessionFactory sessionFactory() {
        return Manager.getSessionFactory();
    }

    // Estadístiques de Hibernate (hibernate.generate_statistics=true als tests).
    protected static Statistics statistics() {
        return sessionFactory().getStatistics();
    }

    // Nombre de files d'una taula.
    protected static long countRows(String table) {
        return sessionFactory().fromSession(session ->
            session.createNativeQuery("SELECT COUNT(*) FROM " + table, Long.class).getSingleResult());
    }

    // Comprova si existeix la fila (employee_id, project_id) a la taula pont.
    protected static boolean linkExists(Long employeeId, Long projectId) {
        long count = sessionFactory().fromSession(session ->
            session.createNativeQuery(
                    "SELECT COUNT(*) FROM employee_project WHERE employee_id = :e AND project_id = :p", Long.class)
                .setParameter("e", employeeId)
                .setParameter("p", projectId)
                .getSingleResult());
        return count > 0;
    }

    // Nombre de files de la taula pont d'un empleat concret.
    protected static long linksOfEmployee(Long employeeId) {
        return sessionFactory().fromSession(session ->
            session.createNativeQuery("SELECT COUNT(*) FROM employee_project WHERE employee_id = :e", Long.class)
                .setParameter("e", employeeId)
                .getSingleResult());
    }

    // Nombre de files de la taula pont d'un projecte concret.
    protected static long linksOfProject(Long projectId) {
        return sessionFactory().fromSession(session ->
            session.createNativeQuery("SELECT COUNT(*) FROM employee_project WHERE project_id = :p", Long.class)
                .setParameter("p", projectId)
                .getSingleResult());
    }
}
