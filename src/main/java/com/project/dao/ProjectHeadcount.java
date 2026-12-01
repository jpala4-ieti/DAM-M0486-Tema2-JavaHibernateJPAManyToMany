package com.project.dao;

/**
 * Resultat d'una consulta d'agregació: nom del projecte i nombre d'empleats.
 *
 * No és una entitat (no té @Entity ni taula): és un DTO (Data Transfer Object).
 * HQL el construeix directament amb "SELECT new com.project.dao.ProjectHeadcount(...)".
 * Un record de Java ja té constructor, getters, equals, hashCode i toString.
 */
public record ProjectHeadcount(String projectName, Long employees) {}
