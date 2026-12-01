package com.project.integration;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.project.Main;

/**
 * TEST D'INTEGRACIÓ: executa el Main sencer i comprova línies clau de la sortida.
 *
 * El Main crea i tanca la seva pròpia SessionFactory. Com que s'executa amb el classpath
 * dels tests, fa servir src/test/resources/hibernate.properties (data/database-test.db).
 */
@DisplayName("Integració: execució completa del Main")
class MainOutputTest {

    private static String output;

    @BeforeAll
    static void runMain() {
        PrintStream original = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try {
            System.setOut(new PrintStream(buffer, true, StandardCharsets.UTF_8));
            Main.main(new String[0]);
        } finally {
            System.setOut(original);
        }
        output = buffer.toString(StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("Mostra totes les fases")
    void allPhases() {
        for (String phase : new String[] {"FASE 1", "FASE 2", "FASE 3", "FASE 4", "FASE 5", "FASE 6"}) {
            assertTrue(output.contains("=== " + phase), "Falta la " + phase);
        }
    }

    @Test
    @DisplayName("Fase 2: les regles de negoci de les inscripcions rebutgen les operacions no vàlides")
    void enrollmentRules() {
        assertAll(
            () -> assertTrue(output.contains("[REBUTJAT] Pere a Hibernate (2 places ocupades)")),
            () -> assertTrue(output.contains("[REBUTJAT] Joan a Hibernate per segona vegada")),
            () -> assertTrue(output.contains("[REBUTJAT] Tornar a acabar una inscripció ja acabada")),
            () -> assertTrue(output.contains("[REBUTJAT] Esborrar el curs Hibernate")),
            () -> assertFalse(output.contains("[OK]"), "Cap acció no vàlida s'ha d'haver acceptat"));
    }

    @Test
    @DisplayName("Fase 2: inscripcions actives, historial amb la parella repetida i places lliures")
    void enrollmentResults() {
        assertAll(
            () -> assertTrue(output.contains("Pere Soler -> Hibernate (des del 2026-11-02)")),
            () -> assertTrue(output.contains("Java 21: Enrollment [ID=3, Data=2026-09-14, Activa=false, Nota=4]")),
            () -> assertTrue(output.contains("Java 21: Enrollment [ID=5, Data=2026-11-02, Activa=true, Nota=-]")),
            () -> assertTrue(output.contains("Cursos amb places lliures: [Java 21, Scrum]")),
            () -> assertTrue(output.contains("Han aprovat Hibernate: [Marta Ferrer]")),
            () -> assertTrue(output.contains("Inscripcions: 3 [Hibernate (nota 8), Java 21 (activa), Java 21 (nota 4)]")));
    }

    @Test
    @DisplayName("Assignar dues vegades el mateix projecte retorna false")
    void repeatedAssignment() {
        assertTrue(output.contains("Assignar de nou Joan a Web Corporativa? false"));
    }

    @Test
    @DisplayName("El projecte creat per cascade (Data Lake) existeix i queda sense empleats en esborrar la Núria")
    void cascadePersistedProject() {
        assertTrue(output.contains("Project [ID=4, Nom=Data Lake, Estat=PLANIFICAT] -> [Núria Vidal]"));
        assertTrue(output.contains("Project [ID=4, Nom=Data Lake, Estat=PLANIFICAT] -> []"));
    }

    @Test
    @DisplayName("Les consultes finals donen el resultat esperat")
    void finalQueries() {
        assertAll(
            () -> assertTrue(output.contains("Empleats del projecte 'App Mòbil': [Marta Ferrer, Laia Puig, Pere Soler i Roca]")),
            () -> assertTrue(output.contains("Projectes ACTIUS: [App Mòbil, Intranet 2.0]")),
            () -> assertTrue(output.contains("Empleats sense projectes: [Joan Garcia]")),
            () -> assertTrue(output.contains("Companys de la Marta: [Pere Soler i Roca, Laia Puig]")),
            () -> assertTrue(output.contains("Projectes: [App Mòbil]")));
    }

    @Test
    @DisplayName("Després d'esborrar 'Web Corporativa' ja no apareix a la fase 5")
    void deletedProjectIsGone() {
        String phase5 = output.substring(output.indexOf("=== FASE 5"), output.indexOf("=== FASE 6"));
        assertFalse(phase5.contains("Nom=Web Corporativa"));
        assertFalse(phase5.contains("Núria Vidal, Salari"));
    }
}
