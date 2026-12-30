package de.acme.speclab.shared;

public class NotFoundException extends RuntimeException {
    public NotFoundException(String message) { super(message); }
}
