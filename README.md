# Exemple Hibernate JPA Many To Many (Empleats, Projectes i Cursos)

![Tests](https://github.com/jpala4-ieti/DAM-M0486-Tema2-JavaHibernateJPAManyToMany/actions/workflows/maven.yml/badge.svg)

Exemple de les **dues maneres de modelar una relació N:M** amb JPA, Hibernate 7.4 i Java 21:

- **Employee N:M Project, amb `@ManyToMany`**: taula pont `employee_project` que només té les dues claus foranes i que gestiona Hibernate. **Employee és el propietari** (`@JoinTable`) i Project el costat invers (`mappedBy`).
- **Employee N:M Course, amb l'entitat d'associació `Enrollment`**: la relació té dades pròpies (data d'inscripció, data de finalització, nota, activa) i regles de negoci (places, no repetir inscripcions actives). Es modela com `Employee 1 ── N Enrollment N ── 1 Course`, amb dues `@ManyToOne`.

És la continuació de l'exemple [DAM-M0486-Tema2-JavaHibernateJPAOneToMany](https://github.com/jpala4-ieti/DAM-M0486-Tema2-JavaHibernateJPAOneToMany) i segueix les mateixes convencions.

---

## Organització del projecte

```
src/main/java/com/project/
├── Main.java                 # Exemple d'ús organitzat per fases
├── domain/                   # Entitats JPA
│   ├── Employee.java         # Propietari de la relació N:M
│   ├── Project.java          # Costat invers de la relació N:M
│   ├── Course.java           # Curs de formació
│   ├── Enrollment.java       # Entitat d'associació Employee <-> Course (dues @ManyToOne)
│   └── ProjectStatus.java    # Enum desat com a text (@Enumerated)
├── dao/
│   ├── Manager.java          # Accés a dades (CRUD, relacions i consultes HQL)
│   └── ProjectHeadcount.java # DTO (record) per a una consulta amb GROUP BY
└── sqliteutils/              # Utilitat per veure les taules de SQLite sense Hibernate
```

## Diagrama de la base de dades

![Esquema de la BD](doc/esquema-bd.svg)

L'esquema és a la carpeta `doc` en tres formats: `esquema-bd.mmd` (font Mermaid, per modificar-lo), `esquema-bd.svg` i `esquema-bd.png`. Correspon a les taules que genera Hibernate amb SQLite. Fixa't en la diferència entre les dues taules intermèdies: `employee_project` té una clau primària composta (`employee_id`, `project_id`), i per això una assignació no es pot repetir; `enrollments` té clau pròpia i columnes pròpies.

La taula pont no és una entitat: la crea i la gestiona Hibernate a partir de `@JoinTable`.
Amb SQLite, Hibernate crea les columnes de clau forana però no les restriccions; amb MySQL sí.

---

## Conceptes clau

| Concepte | On es veu | Per què |
|---|---|---|
| Costat propietari | `Employee.projects` amb `@JoinTable` | Hibernate **només** mira aquest costat per escriure la taula pont |
| Costat invers | `Project.employees` amb `mappedBy` | Afegir només aquí **no es desa** (hi ha un test que ho demostra) |
| Mètodes d'ajuda | `addProject`, `removeProject`, `enrollIn`, `removeEnrollment` | Mantenen els dos costats sincronitzats en memòria |
| Cascades en N:M | `PERSIST` i `MERGE`, **mai** `REMOVE` ni `ALL` | Esborrar un empleat no ha d'esborrar projectes compartits |
| Esborrar el costat invers | `Manager.deleteProject` | Cal desvincular el projecte dels empleats abans d'esborrar-lo |
| `Set` i no `List` | Totes les col·leccions | Sense duplicats a la taula pont i sense `MultipleBagFetchException` |
| LAZY + `JOIN FETCH` | `getEmployeeWithProjects`, `findAllEmployeesWithProjects` | Evita `LazyInitializationException` i el problema N+1 |
| `equals`/`hashCode` per id | Totes les entitats | `hashCode` constant: l'entitat es troba al `Set` abans i després de desar-la |
| `@Enumerated(STRING)` | `Project.status` | Es desa el text (`ACTIU`), no la posició |
| Regles a l'entitat | `Enrollment.complete()` | L'estat només canvia amb mètodes que validen; el Manager carrega i crida |

### Quan `@ManyToMany` no n'hi ha prou

| | `@ManyToMany` (Employee ↔ Project) | Entitat d'associació (Employee ↔ Course) |
|---|---|---|
| Taula intermèdia | `employee_project`: només les dues FK | `enrollments`: id propi, dues FK i columnes pròpies |
| Qui la gestiona | Hibernate, a partir de `@JoinTable` | Nosaltres, com qualsevol entitat |
| Dades de la relació | Cap | Data d'inscripció, data de finalització, nota, activa |
| Repetir la parella | No (clau primària composta) | Sí: un empleat pot tornar a fer un curs acabat |
| Mapeig | `@ManyToMany` + `@JoinTable` / `mappedBy` | Dues `@ManyToOne` a Enrollment i dues `@OneToMany(mappedBy)` |
| Quan fer-la servir | La relació és només "està relacionat amb" | La relació té atributs, estat o historial |

En cas de dubte, l'entitat d'associació és l'opció més flexible: si més endavant la relació necessita una dada nova, n'hi ha prou d'afegir una columna. Passar d'un `@ManyToMany` a una entitat d'associació obliga a canviar el model i el codi que l'utilitza.

Cascades de l'entitat d'associació: les inscripcions són l'historial de l'**empleat** (`cascade = ALL`, `orphanRemoval = true` a `Employee.enrollments`). `Course.enrollments` no té cascade: esborrar un curs amb inscripcions no es permet.

### Mètodes del Manager

| Tipus | Mètodes |
|---|---|
| Crear | `addEmployee`, `addProject`, `addCourse` |
| Actualitzar | `updateEmployee`, `updateProject` |
| Relació N:M (`@ManyToMany`) | `assignEmployeeToProject`, `unassignEmployeeFromProject`, `updateEmployeeProjects` |
| Entitat d'associació | `enrollEmployee`, `completeEnrollment`, `cancelEnrollment` |
| Llegir | `findAll`, `findById`, `getEmployeeWithProjects`, `getEmployeeWithEnrollmentsAndProjects`, `getProjectWithEmployees`, `findAllEmployeesWithProjects`, `findAllProjectsWithEmployees` |
| Consultes HQL | `findEmployeesByProjectName`, `findActiveEnrollments`, `findEnrollmentHistory`, `findEmployeesWhoPassed`, `findCoursesWithFreeSeats`, `findProjectsByStatus`, `findEmployeesWithoutProjects`, `findColleagues`, `countEmployeesPerProject` |
| Esborrar | `deleteEmployee`, `deleteProject`, `deleteCourse` |

Criteri d'errors: actualitzar o esborrar un id inexistent retorna `false`; crear una relació amb una entitat inexistent llança `IllegalArgumentException`; incomplir una regla de negoci (curs ple, inscripció ja acabada...) llança `IllegalStateException`. En els dos últims casos la transacció fa *rollback*.

---

## Compilació i execució

```bash
mvn clean compile
```

### Execució amb script (recomanat)
**Windows (PowerShell):**
```bash
.\run.ps1 com.project.Main
.\run.ps1 com.project.sqliteutils.MainSQLite
```
**Linux/macOS:**
```bash
./run.sh com.project.Main
./run.sh com.project.sqliteutils.MainSQLite
```

### Execució directa amb java (jar package)
`mvn clean package` genera un jar únic amb totes les dependències:
```bash
mvn clean package
java --add-opens java.base/java.lang=ALL-UNNAMED --add-opens java.base/java.nio=ALL-UNNAMED --add-opens java.base/java.util=ALL-UNNAMED -jar target/hibernate-jpa-many-to-many-1.0.0.jar
```

---

## Tests

Els tests fan servir la mateixa base de dades (SQLite) però en un altre fitxer: `data/database-test.db` (configurat a `src/test/resources/hibernate.properties`). Abans de cada test es buiden totes les taules, de manera que cada test és independent.

| Classe | Què comprova |
|---|---|
| `domain.DomainModelTest` | Mètodes d'ajuda, regles d'`Enrollment`, `equals`/`hashCode` i `toString` (sense BBDD) |
| `dao.SchemaTest` | Taules i columnes generades, claus primàries (composta i pròpia), clau autoincremental, enum com a text, `UNIQUE` |
| `dao.EmployeeCrudTest` | CRUD d'empleats, cascades (taula pont i inscripcions) i `LazyInitializationException` |
| `dao.EnrollmentTest` | Entitat d'associació: regles de negoci, *rollback*, `orphanRemoval`, consultes amb dos `JOIN FETCH` i subconsulta |
| `dao.ProjectCrudTest` | CRUD de projectes i esborrat del costat invers |
| `dao.ManyToManyTest` | Taula pont, propietari vs invers, `CascadeType.PERSIST`, *rollback* |
| `dao.QueryTest` | Consultes HQL, `DISTINCT`, `IS EMPTY`, `GROUP BY`, JOIN FETCH i problema N+1 |
| `integration.MainOutputTest` | Executa el `Main` i en comprova la sortida |

Els tests de N:M comproven la taula pont amb SQL natiu (`DatabaseTestBase`): així no es *creuen* el que diu el Manager, miren què hi ha realment a la BBDD. El test del problema N+1 compta les consultes amb les estadístiques de Hibernate (`hibernate.generate_statistics=true`).

```bash
# Executar TOTS els tests
mvn test
# Una classe de test
mvn test "-Dtest=ManyToManyTest"
# Un sol test (classe#mètode)
mvn test "-Dtest=EmployeeCrudTest#deleteEmployeeKeepsProjects"
# Totes les classes que acabin en CrudTest
mvn test "-Dtest=*CrudTest"
```

---

## Base de dades

### SQLite (per defecte)
- Fitxer: `./data/database.db` (Main) i `./data/database-test.db` (tests).
- `hibernate.hbm2ddl.auto=create`: les taules es tornen a crear a cada execució.
- SQLite no té tipus de data: Hibernate desa els `LocalDate` com a número (mil·lisegons). Amb MySQL es creen columnes `date`.
- `hibernate.column_ordering_strategy=legacy`: **no s'ha de treure**. Amb Hibernate 7.4 i SQLite, sense aquesta línia la clau primària de les taules amb camps `int` es desa a NULL (vegeu la presentació A2.2). Hi ha un test que ho comprova.

### MySQL amb Docker
El fitxer `docker/docker-compose.yml` arrenca un MySQL al port 3008, i `src/test/resources/hibernate-mysql.properties` té la configuració per connectar-s'hi amb `Manager.createSessionFactory("hibernate-mysql.properties")`.

```bash
cd docker
docker-compose up -d     # iniciar
docker-compose ps        # comprovar que funciona
docker-compose logs      # veure els logs
docker-compose down      # aturar
```

---

## Errors comuns

| Error | Causa | Solució |
|---|---|---|
| La relació N:M no es desa | Només s'ha modificat el costat invers (`project.getEmployees().add(...)`) | Fer servir els mètodes d'ajuda, que modifiquen el costat propietari |
| `LazyInitializationException` | S'accedeix a una col·lecció LAZY amb la sessió tancada | Carregar-la a la consulta amb `JOIN FETCH` (no passar-la a EAGER) |
| Files òrfenes a la taula pont / error de FK a MySQL | S'ha esborrat un projecte sense desvincular-lo | `project.removeAllEmployees()` abans de `session.remove(project)` |
| Es perden projectes en esborrar un empleat | `CascadeType.REMOVE` o `ALL` en un `@ManyToMany` | Només `PERSIST` i `MERGE` |
| `StackOverflowError` a `toString()` | El `toString()` recorre la relació bidireccional | No incloure col·leccions al `toString()` |
| `MultipleBagFetchException` | Dues col·leccions `List` amb `JOIN FETCH` | Fer servir `Set`, o dues consultes a la mateixa sessió |
| `FetchNotFoundException` en llegir inscripcions | S'ha esborrat un curs que tenia inscripcions (SQLite no té FK reals que ho impedeixin) | Comprovar-ho abans d'esborrar, com fa `deleteCourse` |
| Clau primària a NULL amb SQLite | Falta `hibernate.column_ordering_strategy=legacy` | Afegir-la a `hibernate.properties` |

---

## Llicència

Aquest projecte està sota la llicència **GNU General Public License v3.0**. Consulta el fitxer `LICENSE` per més detalls.
