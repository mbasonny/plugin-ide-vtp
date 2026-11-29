package dev.sonnymba.vtp.showcase.catalogue;

public class ReferenceDejaUtiliseeException extends RuntimeException {

    public ReferenceDejaUtiliseeException(String reference) {
        super("La référence " + reference + " est déjà utilisée");
    }
}
