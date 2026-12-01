# Exemple Hibernate JPA Many To Many (Empleats, Contactes i Projectes)

![Tests](https://github.com/jpala4-ieti/DAM-M0486-Tema2-JavaHibernateJPAManyToMany/actions/workflows/maven.yml/badge.svg)

Exemple de relacions JPA amb Hibernate 7.4 i Java 21:

- **Employee 1:N Contact**: relació pare-fill (`cascade = ALL`, `orphanRemoval = true`).
- **Employee N:M Project**: relació molts a molts amb taula pont `employee_project`. **Employee és el propietari** (`@JoinTable`) i Project el costat invers (`mappedBy`).

És la continuació de l'exemple [DAM-M0486-Tema2-JavaHibernateJPAOneToMany](https://github.com/jpala4-ieti/DAM-M0486-Tema2-JavaHibernateJPAOneToMany) i segueix les mateixes convencions.

---

## Organització del projecte

```
src/main/java/com/project/
├── Main.java                 # Exemple d'ús organitzat per fases
├── domain/                   # Entitats JPA
│   ├── Employee.java         # Propietari de la relació N:M
│   ├── Project.java          # Costat invers de la relació N:M
│   ├── Contact.java          # Propietari de la relació 1:N (té la FK)
│   └── ProjectStatus.java    # Enum desat com a text (@Enumerated)
├── dao/
│   ├── Manager.java          # Accés a dades (CRUD, relacions i consultes HQL)
│   └── ProjectHeadcount.java # DTO (record) per a una consulta amb GROUP BY
└── sqliteutils/              # Utilitat per veure les taules de SQLite sense Hibernate
```

## Diagrama de la base de dades

```
┌──────────────┐        ┌──────────────────┐        ┌──────────────┐
│  employees   │        │ employee_project │        │   projects   │
├──────────────┤        ├──────────────────┤        ├──────────────┤
│ employeeId PK│◄───────│ employee_id  FK  │        │ projectId PK │
│ firstName    │        │ project_id   FK  │───────►│ name (UNIQUE)│
│ lastName     │        └──────────────────┘        │ description  │
│ salary       │                                    │ status       │
└──────────────┘                                    └──────────────┘
       ▲
       │        ┌──────────────────┐
       │        │     contacts     │
       │        ├──────────────────┤
       │        │ contactId     PK │
       └────────│ employee_id   FK │
                │ contactType      │
                │ contact_value    │
                │ description      │
                └──────────────────┘
```

La taula pont no és una entitat: la crea i la gestiona Hibernate a partir de `@JoinTable`.
Amb SQLite, Hibernate crea les columnes de clau forana però no les restriccions; amb MySQL sí.

---

## Conceptes clau

| Concepte | On es veu | Per què |
|---|---|---|
| Costat propietari | `Employee.projects` amb `@JoinTable` | Hibernate **només** mira aquest costat per escriure la taula pont |
| Costat invers | `Project.employees` amb `mappedBy` | Afegir només aquí **no es desa** (hi ha un test que ho demostra) |
| Mètodes d'ajuda | `addProject`, `removeProject`, `addContact`... | Mantenen els dos costats sincronitzats en memòria |
| Cascades en N:M | `PERSIST` i `MERGE`, **mai** `REMOVE` ni `ALL` | Esborrar un empleat no ha d'esborrar projectes compartits |
| Esborrar el costat invers | `Manager.deleteProject` | Cal desvincular el projecte dels empleats abans d'esborrar-lo |
| `Set` i no `List` | Totes les col·leccions | Sense duplicats a la taula pont i sense `MultipleBagFetchException` |
| LAZY + `JOIN FETCH` | `getEmployeeWithProjects`, `findAllEmployeesWithProjects` | Evita `LazyInitializationException` i el problema N+1 |
| `equals`/`hashCode` per id | Totes les entitats | `hashCode` constant: l'entitat es troba al `Set` abans i després de desar-la |
| `@Enumerated(STRING)` | `Project.status` | Es desa el text (`ACTIU`), no la posició |

### Mètodes del Manager

| Tipus | Mètodes |
|---|---|
| Crear | `addEmployee`, `addProject`, `addContactToEmployee` |
| Actualitzar | `updateEmployee`, `updateProject`, `updateContact` |
| Relació N:M | `assignEmployeeToProject`, `unassignEmployeeFromProject`, `updateEmployeeProjects` |
| Llegir | `findAll`, `findById`, `getEmployeeWithProjects`, `getEmployeeWithContactsAndProjects`, `getProjectWithEmployees`, `findAllEmployeesWithProjects`, `findAllProjectsWithEmployees` |
| Consultes HQL | `findEmployeesByProjectName`, `findEmployeesByContactType`, `findContactsByEmployeeAndType`, `findProjectsByStatus`, `findEmployeesWithoutProjects`, `findColleagues`, `countEmployeesPerProject` |
| Esborrar | `deleteEmployee`, `deleteProject`, `removeContactFromEmployee` |

Criteri d'errors: actualitzar o esborrar un id inexistent retorna `false`; crear una relació amb una entitat inexistent llança `IllegalArgumentException` i la transacció fa *rollback*.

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
| `domain.DomainModelTest` | Mètodes d'ajuda, `equals`/`hashCode` i `toString` (sense BBDD) |
| `dao.SchemaTest` | Taules i columnes generades, clau autoincremental, enum com a text, `UNIQUE` |
| `dao.EmployeeCrudTest` | CRUD d'empleats, cascades i `LazyInitializationException` |
| `dao.ContactTest` | Relació 1:N, `orphanRemoval` i `NOT NULL` a la FK |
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
| Clau primària a NULL amb SQLite | Falta `hibernate.column_ordering_strategy=legacy` | Afegir-la a `hibernate.properties` |

---

## Llicència

Aquest projecte està sota la llicència **GNU General Public License v3.0**. Consulta el fitxer `LICENSE` per més detalls.
