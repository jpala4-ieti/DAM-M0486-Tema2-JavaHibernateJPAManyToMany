package com.project.dao;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.project.domain.Contact;
import com.project.domain.Employee;
import com.project.support.DatabaseTestBase;

@DisplayName("Relació 1:N Employee -> Contact")
class ContactTest extends DatabaseTestBase {

    private Employee anna;
    private Employee pau;

    // S'executa DESPRÉS del @BeforeEach de la classe base (que buida la BBDD).
    @BeforeEach
    void createEmployees() {
        anna = Manager.addEmployee("Anna", "Roig", 30000);
        pau = Manager.addEmployee("Pau", "Mas", 31000);
    }

    private Long employeeIdOfContact(Long contactId) {
        return sessionFactory().fromSession(session ->
            session.createNativeQuery("SELECT employee_id FROM contacts WHERE contactId = :id", Long.class)
                .setParameter("id", contactId)
                .getSingleResult());
    }

    @Test
    @DisplayName("addContactToEmployee desa el contacte amb la clau forana de l'empleat")
    void addContact() {
        Contact c = Manager.addContactToEmployee(anna.getEmployeeId(), "EMAIL", "anna@empresa.cat", "Feina");

        assertNotNull(c.getContactId(), "flush() fa que el contacte ja tingui id en retornar-lo");
        assertEquals(anna.getEmployeeId(), employeeIdOfContact(c.getContactId()));
    }

    @Test
    @DisplayName("Afegir un contacte a un empleat inexistent llança IllegalArgumentException i no desa res")
    void addContactToMissingEmployee() {
        assertThrows(IllegalArgumentException.class,
            () -> Manager.addContactToEmployee(9999L, "EMAIL", "ningu@empresa.cat", null));
        assertEquals(0, countRows("contacts"));
    }

    @Test
    @DisplayName("Un empleat pot tenir diversos contactes")
    void severalContacts() {
        Manager.addContactToEmployee(anna.getEmployeeId(), "EMAIL", "anna@empresa.cat", null);
        Manager.addContactToEmployee(anna.getEmployeeId(), "EMAIL", "anna@gmail.com", null);
        Manager.addContactToEmployee(anna.getEmployeeId(), "PHONE", "600000000", null);

        Employee loaded = Manager.getEmployeeWithContactsAndProjects(anna.getEmployeeId());

        assertEquals(3, loaded.getContacts().size());
        assertTrue(loaded.getContacts().stream().allMatch(c -> c.getEmployee() == loaded),
            "Cada contacte apunta al mateix objecte Employee de la sessió");
    }

    @Test
    @DisplayName("updateContact modifica el contacte; amb un id inexistent retorna false")
    void updateContact() {
        Contact c = Manager.addContactToEmployee(anna.getEmployeeId(), "EMAIL", "anna@empresa.cat", null);

        assertTrue(Manager.updateContact(c.getContactId(), "EMAIL", "anna.roig@empresa.cat", "Nou"));
        assertFalse(Manager.updateContact(9999L, "EMAIL", "x", null));

        Contact reloaded = Manager.findById(Contact.class, c.getContactId());
        assertEquals("anna.roig@empresa.cat", reloaded.getValue());
        assertEquals("Nou", reloaded.getDescription());
    }

    @Test
    @DisplayName("Treure un contacte de la col·lecció l'esborra de la BBDD (orphanRemoval)")
    void orphanRemoval() {
        Contact email = Manager.addContactToEmployee(anna.getEmployeeId(), "EMAIL", "anna@empresa.cat", null);
        Manager.addContactToEmployee(anna.getEmployeeId(), "PHONE", "600000000", null);

        assertTrue(Manager.removeContactFromEmployee(anna.getEmployeeId(), email.getContactId()));

        assertEquals(1, countRows("contacts"));
        assertNull(Manager.findById(Contact.class, email.getContactId()));
    }

    @Test
    @DisplayName("No es pot treure a un empleat el contacte d'un altre")
    void cannotRemoveContactOfAnotherEmployee() {
        Contact pauEmail = Manager.addContactToEmployee(pau.getEmployeeId(), "EMAIL", "pau@empresa.cat", null);

        assertFalse(Manager.removeContactFromEmployee(anna.getEmployeeId(), pauEmail.getContactId()));

        assertEquals(1, countRows("contacts"));
        assertEquals(pau.getEmployeeId(), employeeIdOfContact(pauEmail.getContactId()));
    }

    @Test
    @DisplayName("findContactsByEmployeeAndType filtra per empleat i per tipus")
    void findContactsByEmployeeAndType() {
        Manager.addContactToEmployee(anna.getEmployeeId(), "EMAIL", "anna@empresa.cat", null);
        Manager.addContactToEmployee(anna.getEmployeeId(), "EMAIL", "anna@gmail.com", null);
        Manager.addContactToEmployee(anna.getEmployeeId(), "PHONE", "600000000", null);
        Manager.addContactToEmployee(pau.getEmployeeId(), "EMAIL", "pau@empresa.cat", null);

        List<Contact> emails = Manager.findContactsByEmployeeAndType(anna.getEmployeeId(), "EMAIL");

        assertEquals(2, emails.size());
        assertTrue(emails.stream().allMatch(c -> c.getContactType().equals("EMAIL")));
        assertTrue(Manager.findContactsByEmployeeAndType(pau.getEmployeeId(), "PHONE").isEmpty());
    }

    @Test
    @DisplayName("Un contacte sense empleat no es pot desar (NOT NULL a employee_id)")
    void contactRequiresEmployee() {
        assertThrows(RuntimeException.class, () ->
            sessionFactory().inTransaction(session ->
                session.persist(new Contact("EMAIL", "orfe@empresa.cat", null))));
        assertEquals(0, countRows("contacts"));
    }
}
