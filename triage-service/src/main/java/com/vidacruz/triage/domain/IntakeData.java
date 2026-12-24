package com.vidacruz.triage.domain;

public record IntakeData(String fullName, int age, VitalSigns vitalSigns, String chiefComplaint) {
}
