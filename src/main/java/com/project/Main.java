package com.project;

import java.io.File;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.project.dao.Manager;
import com.project.dao.ProjectHeadcount;
import com.project.domain.Course;
import com.project.domain.Employee;
import com.project.domain.Enrollment;
import com.project.domain.Project;
import com.project.domain.ProjectStatus;

/**
 * Exemple de les DUES maneres de modelar una relació N:M amb JPA i Hibernate:
 * - Employee N:M Project  -> @ManyToMany "pur" (taula pont employee_project, sense dades pròpies)
 * - Employee N:M Course   -> entitat d'associació Enrollment (data, nota, activa...)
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

            Course java = Manager.addCourse("Java 21", 20, 3);
            Course hibernate = Manager.addCourse("Hibernate", 30, 2);
            Manager.addCourse("Scrum", 10, 10);

            printState("FASE 1. CREACIÓ", "Empleats, projectes i cursos, encara sense relacions");

            // ───────────────────────────────────────────────────────────────
            // FASE 2: Entitat d'associació (inscripcions a cursos)
            // ───────────────────────────────────────────────────────────────

            System.out.println("\n=== FASE 2. INSCRIPCIONS (entitat d'associació) ===");
            LocalDate setembre = LocalDate.of(2026, 9, 14);

            Manager.enrollEmployee(joan.getEmployeeId(), hibernate.getCourseId(), setembre);
            Enrollment martaHibernate = Manager.enrollEmployee(marta.getEmployeeId(), hibernate.getCourseId(), setembre);
            Enrollment martaJava = Manager.enrollEmployee(marta.getEmployeeId(), java.getCourseId(), setembre);

            // Regles de negoci: es llança IllegalStateException i la transacció fa rollback
            tryAction("Pere a Hibernate (2 places ocupades)",
                () -> Manager.enrollEmployee(pere.getEmployeeId(), hibernate.getCourseId(), setembre));
            tryAction("Joan a Hibernate per segona vegada",
                () -> Manager.enrollEmployee(joan.getEmployeeId(), hibernate.getCourseId(), setembre));

            // Acabar una inscripció allibera la plaça
            Manager.completeEnrollment(martaHibernate.getEnrollmentId(), LocalDate.of(2026, 10, 30), 8);
            Manager.enrollEmployee(pere.getEmployeeId(), hibernate.getCourseId(), LocalDate.of(2026, 11, 2));

            // Suspendre i tornar-se a inscriure: la parella (Marta, Java 21) es repeteix,
            // cosa impossible amb un @ManyToMany (la taula pont no admet duplicats)
            Manager.completeEnrollment(martaJava.getEnrollmentId(), LocalDate.of(2026, 10, 15), 4);
            Manager.enrollEmployee(marta.getEmployeeId(), java.getCourseId(), LocalDate.of(2026, 11, 2));

            tryAction("Tornar a acabar una inscripció ja acabada",
                () -> Manager.completeEnrollment(martaJava.getEnrollmentId(), LocalDate.of(2026, 11, 30), 9));

            System.out.println("Inscripcions actives:");
            for (Enrollment e : Manager.findActiveEnrollments()) {
                System.out.println("  " + e.getEmployee().getFullName() + " -> " + e.getCourse().getTitle()
                        + " (des del " + e.getEnrollmentDate() + ")");
            }
            System.out.println("Historial de la Marta:");
            for (Enrollment e : Manager.findEnrollmentHistory(marta.getEmployeeId())) {
                System.out.println("  " + e.getCourse().getTitle() + ": " + e);
            }
            System.out.println("Cursos amb places lliures: " + Manager.findCoursesWithFreeSeats().stream()
                    .map(Course::getTitle).collect(Collectors.toList()));

            // ───────────────────────────────────────────────────────────────
            // FASE 3: Relació N:M amb @ManyToMany (assignar empleats a projectes)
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

            printState("FASE 4. ACTUALITZACIONS", "Canvi de noms i estats, i desassignació");

            // ───────────────────────────────────────────────────────────────
            // FASE 5: Esborrats
            // ───────────────────────────────────────────────────────────────

            // Esborrar un projecte (costat INVERS): cal desvincular-lo abans dels empleats
            Manager.deleteProject(web.getProjectId());
            // Esborrar un empleat (costat PROPIETARI): s'esborren les seves files de la taula pont
            // i, pel CascadeType.ALL, les seves inscripcions
            Manager.deleteEmployee(nuria.getEmployeeId());
            // Un curs amb inscripcions no es pot esborrar (es perdria l'historial)
            tryAction("Esborrar el curs Hibernate", () -> Manager.deleteCourse(hibernate.getCourseId()));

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
            System.out.println("Han aprovat Hibernate: " + names(Manager.findEmployeesWhoPassed("Hibernate")));
            System.out.println("Empleats per projecte:");
            for (ProjectHeadcount row : Manager.countEmployeesPerProject()) {
                System.out.printf("  %-15s %d%n", row.projectName(), row.employees());
            }

            Employee detail = Manager.getEmployeeWithEnrollmentsAndProjects(marta.getEmployeeId());
            System.out.println("Fitxa de la Marta: " + detail);
            System.out.println("  Inscripcions: " + detail.getEnrollments().size() + " " + detail.getEnrollments().stream()
                    .map(e -> e.getCourse().getTitle() + (e.isActive() ? " (activa)" : " (nota " + e.getGrade() + ")"))
                    .sorted().collect(Collectors.toList()));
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

    // Executa una acció que ha de fallar per una regla de negoci i mostra el motiu.
    private static void tryAction(String description, Runnable action) {
        try {
            action.run();
            System.out.println("  [OK] " + description);
        } catch (IllegalStateException e) {
            System.out.println("  [REBUTJAT] " + description + ": " + e.getMessage());
        }
    }

    private static List<String> names(List<Employee> employees) {
        return employees.stream().map(Employee::getFullName).collect(Collectors.toList());
    }
}
