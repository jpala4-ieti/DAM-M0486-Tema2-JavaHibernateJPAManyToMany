package com.project;

import java.io.File;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.project.dao.Manager;
import com.project.dao.ProjectHeadcount;
import com.project.domain.Contact;
import com.project.domain.Employee;
import com.project.domain.Project;
import com.project.domain.ProjectStatus;

/**
 * Exemple de relacions JPA amb Hibernate:
 * - Employee 1:N Contact  (pare-fill, cascade ALL + orphanRemoval)
 * - Employee N:M Project  (taula pont employee_project, Employee és el propietari)
 *
 * El programa s'organitza en FASES. Cada fase mostra l'estat de la BBDD.
 */
public class Main {

    public static void main(String[] args) {

        // PREPARACIÓ: Crea el directori "data" si no existeix i inicialitza Hibernate.
        String basePath = System.getProperty("user.dir") + "/data/";
        File dir = new File(basePath);
        if (!dir.exists()) dir.mkdirs();

        Manager.createSessionFactory();

        try {
            // ───────────────────────────────────────────────────────────────
            // FASE 1: Creació d'entitats sense relacions
            // ───────────────────────────────────────────────────────────────

            Employee joan = Manager.addEmployee("Joan", "Garcia", 35000);
            Employee marta = Manager.addEmployee("Marta", "Ferrer", 42000);
            Employee pere = Manager.addEmployee("Pere", "Soler", 38000);
            Employee laia = Manager.addEmployee("Laia", "Puig", 45000);
            Employee nuria = Manager.addEmployee("Núria", "Vidal", 31000);

            Project web = Manager.addProject("Web Corporativa", "Web responsive de l'empresa", ProjectStatus.ACTIU);
            Project app = Manager.addProject("App Mòbil", "Aplicació Android/iOS", ProjectStatus.ACTIU);
            Project intranet = Manager.addProject("Intranet", "Portal intern", ProjectStatus.PLANIFICAT);

            printState("FASE 1. CREACIÓ", "Empleats i projectes, encara sense relacions");

            // ───────────────────────────────────────────────────────────────
            // FASE 2: Relació 1:N (contactes de cada empleat)
            // ───────────────────────────────────────────────────────────────

            Manager.addContactToEmployee(joan.getEmployeeId(), "EMAIL", "joan.garcia@empresa.cat", "Corporatiu");
            Manager.addContactToEmployee(joan.getEmployeeId(), "PHONE", "666111222", "Mòbil");
            Manager.addContactToEmployee(marta.getEmployeeId(), "EMAIL", "marta.ferrer@empresa.cat", "Corporatiu");
            Manager.addContactToEmployee(marta.getEmployeeId(), "EMAIL", "martaf@gmail.com", "Personal");
            Manager.addContactToEmployee(pere.getEmployeeId(), "PHONE", "666555666", "Empresa");
            Contact laiaAddress = Manager.addContactToEmployee(laia.getEmployeeId(), "ADDRESS", "Av. Diagonal 100, Barcelona", "Oficina");

            System.out.println("\n=== FASE 2. CONTACTES (1:N) ===");
            System.out.println("Empleats amb email: " + names(Manager.findEmployeesByContactType("EMAIL")));
            System.out.println("Empleats amb telèfon: " + names(Manager.findEmployeesByContactType("PHONE")));

            // ───────────────────────────────────────────────────────────────
            // FASE 3: Relació N:M (assignar empleats a projectes)
            // ───────────────────────────────────────────────────────────────

            // Assignació d'un en un
            Manager.assignEmployeeToProject(joan.getEmployeeId(), web.getProjectId());
            Manager.assignEmployeeToProject(joan.getEmployeeId(), intranet.getProjectId());
            Manager.assignEmployeeToProject(marta.getEmployeeId(), web.getProjectId());
            Manager.assignEmployeeToProject(marta.getEmployeeId(), app.getProjectId());

            // Assignació de cop: l'empleat queda EXACTAMENT amb aquests projectes
            Manager.updateEmployeeProjects(pere.getEmployeeId(), Set.of(app));
            Manager.updateEmployeeProjects(laia.getEmployeeId(), Set.of(app, intranet));

            // Assignar dues vegades el mateix projecte no crea una fila duplicada
            boolean repeated = Manager.assignEmployeeToProject(joan.getEmployeeId(), web.getProjectId());
            System.out.println("Assignar de nou Joan a Web Corporativa? " + repeated);

            // CASCADE PERSIST: un projecte nou (sense id) es desa en assignar-lo a l'empleat
            Project dataLake = new Project("Data Lake", "Plataforma de dades", ProjectStatus.PLANIFICAT);
            Manager.updateEmployeeProjects(nuria.getEmployeeId(), Set.of(dataLake));

            printState("FASE 3. ASSIGNACIONS N:M", "Després d'assignar empleats a projectes");

            // ───────────────────────────────────────────────────────────────
            // FASE 4: Actualitzacions
            // ───────────────────────────────────────────────────────────────

            Manager.updateEmployee(pere.getEmployeeId(), "Pere", "Soler i Roca", 39500);
            Manager.updateProject(intranet.getProjectId(), "Intranet 2.0", "Portal intern renovat", ProjectStatus.ACTIU);
            Manager.unassignEmployeeFromProject(joan.getEmployeeId(), intranet.getProjectId());
            Manager.removeContactFromEmployee(laia.getEmployeeId(), laiaAddress.getContactId());

            printState("FASE 4. ACTUALITZACIONS", "Canvi de noms i estats, i desassignació");

            // ───────────────────────────────────────────────────────────────
            // FASE 5: Esborrats
            // ───────────────────────────────────────────────────────────────

            // Esborrar un projecte (costat INVERS): cal desvincular-lo abans dels empleats
            Manager.deleteProject(web.getProjectId());
            // Esborrar un empleat (costat PROPIETARI): s'esborren les seves files de la taula pont
            Manager.deleteEmployee(nuria.getEmployeeId());

            printState("FASE 5. ESBORRATS", "Sense 'Web Corporativa' ni la Núria ('Data Lake' es manté)");

            // ───────────────────────────────────────────────────────────────
            // FASE 6: Consultes HQL
            // ───────────────────────────────────────────────────────────────

            System.out.println("\n=== FASE 6. CONSULTES HQL ===");
            System.out.println("Empleats del projecte 'App Mòbil': " + names(Manager.findEmployeesByProjectName("App Mòbil")));
            System.out.println("Projectes ACTIUS: " + Manager.findProjectsByStatus(ProjectStatus.ACTIU).stream()
                    .map(Project::getName).collect(Collectors.toList()));
            System.out.println("Empleats sense projectes: " + names(Manager.findEmployeesWithoutProjects()));
            System.out.println("Companys de la Marta: " + names(Manager.findColleagues(marta.getEmployeeId())));
            System.out.println("Empleats per projecte:");
            for (ProjectHeadcount row : Manager.countEmployeesPerProject()) {
                System.out.printf("  %-15s %d%n", row.projectName(), row.employees());
            }

            Employee detail = Manager.getEmployeeWithContactsAndProjects(marta.getEmployeeId());
            System.out.println("Fitxa de la Marta: " + detail);
            System.out.println("  Contactes: " + detail.getContacts().stream()
                    .map(c -> c.getContactType() + "=" + c.getValue()).sorted().collect(Collectors.toList()));
            System.out.println("  Projectes: " + detail.getProjects().stream()
                    .map(Project::getName).sorted().collect(Collectors.toList()));

        } finally {
            // Sempre es tanca la SessionFactory, encara que hi hagi hagut un error.
            Manager.close();
        }
    }

    // Mostra empleats amb projectes i projectes amb empleats (una consulta amb JOIN FETCH cada llistat).
    private static void printState(String phase, String description) {
        System.out.println("\n=== " + phase + " ===");
        System.out.println("(" + description + ")");

        System.out.println("Empleats:");
        for (Employee e : Manager.findAllEmployeesWithProjects()) {
            List<String> projects = e.getProjects().stream().map(Project::getName).sorted().collect(Collectors.toList());
            System.out.println("  " + e + " -> " + projects);
        }

        System.out.println("Projectes:");
        for (Project p : Manager.findAllProjectsWithEmployees()) {
            List<String> employees = p.getEmployees().stream().map(Employee::getFullName).sorted().collect(Collectors.toList());
            System.out.println("  " + p + " -> " + employees);
        }
    }

    private static List<String> names(List<Employee> employees) {
        return employees.stream().map(Employee::getFullName).collect(Collectors.toList());
    }
}
