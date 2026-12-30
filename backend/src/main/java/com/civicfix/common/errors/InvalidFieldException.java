package com.civicfix.common.errors;

/** A field that has the right shape but fails a check that needs the database or the file content. */
public class InvalidFieldException extends RuntimeException {

    private final String field;

    public InvalidFieldException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String field() {
        return field;
    }
}
