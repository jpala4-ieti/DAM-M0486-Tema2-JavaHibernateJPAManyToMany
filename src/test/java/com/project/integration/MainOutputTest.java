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
