package com.project.domain;

import jakarta.persistence.*;
import java.io.Serializable;

/**
 * Entitat CONTACT (dada de contacte d'un empleat: email, telèfon, adreça...).
 *
 * És el costat PROPIETARI de la relació 1:N amb Employee: té la @JoinColumn,
 * és a dir, la clau forana employee_id és a la taula contacts.
 */
@Entity
@Table(name = "contacts")
public class Contact implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "contactId")
    private Long contactId;

    // Tipus de contacte: "EMAIL", "PHONE", "ADDRESS"...
    @Column(name = "contactType", nullable = false, length = 50)
    private String contactType;

    // La columna es diu contact_value perquè VALUE és una paraula reservada en alguns SGBD.
    @Column(name = "contact_value", nullable = false, length = 255)
    private String value;

    @Column(name = "description", length = 255)
    private String description;

    // RELACIÓ MANY-TO-ONE (molts contactes pertanyen a un empleat). Costat PROPIETARI.
    // - @ManyToOne és EAGER per defecte: el passem a LAZY i carreguem l'empleat quan calgui.
    // - nullable = false: un contacte sempre té empleat (NOT NULL a la FK).
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    public Contact() {}

    public Contact(String contactType, String value, String description) {
        this.contactType = contactType;
        this.value = value;
        this.description = description;
    }

    public Long getContactId() { return contactId; }
    public void setContactId(Long contactId) { this.contactId = contactId; }
    public String getContactType() { return contactType; }
    public void setContactType(String contactType) { this.contactType = contactType; }
    public String getValue() { return value; }
    public void setValue(String value) { this.value = value; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Employee getEmployee() { return employee; }

    // Normalment no es crida directament: ho fan Employee.addContact() i removeContact().
    public void setEmployee(Employee employee) { this.employee = employee; }

    // toString() sense l'empleat: si fos un proxy LAZY amb la sessió tancada, petaria.
    @Override
    public String toString() {
        return String.format("Contact [ID=%d, Tipus=%s, Valor=%s]", contactId, contactType, value);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Contact other)) return false;
        return contactId != null && contactId.equals(other.getContactId());
    }

    @Override
    public int hashCode() {
        return Contact.class.hashCode();
    }
}
