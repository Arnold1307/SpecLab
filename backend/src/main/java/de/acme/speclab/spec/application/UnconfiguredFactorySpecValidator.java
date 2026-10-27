package de.acme.speclab.spec.application;

/** Standard, solange kein Validator eingerichtet ist. Liefert nie ein „gültig“ (fail closed). */
public class UnconfiguredFactorySpecValidator implements FactorySpecValidator {

    @Override
    public ValidationOutcome validate(String json) {
        return new Unavailable("Der Validator für factory-spec/v1 ist für diese Installation nicht eingerichtet.");
    }
}
