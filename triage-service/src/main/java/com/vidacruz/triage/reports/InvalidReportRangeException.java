package com.vidacruz.triage.reports;

public class InvalidReportRangeException extends RuntimeException {

    private final String field;

    InvalidReportRangeException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String field() {
        return field;
    }
}
