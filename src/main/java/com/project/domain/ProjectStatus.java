package com.project.domain;

/**
 * Estats possibles d'un projecte.
 *
 * Fer servir un enum (i no un String) evita errors de tipus "ACTTIU" o "actiu":
 * el compilador només accepta els valors definits aquí.
 * A la BBDD es desa el NOM de la constant gràcies a @Enumerated(EnumType.STRING).
 */
public enum ProjectStatus {
    PLANIFICAT,
    ACTIU,
    COMPLETAT
}
