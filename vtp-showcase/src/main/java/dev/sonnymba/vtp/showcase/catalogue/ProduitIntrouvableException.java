package dev.sonnymba.vtp.showcase.catalogue;

public class ProduitIntrouvableException extends RuntimeException {

    public ProduitIntrouvableException(long id) {
        super("Produit " + id + " introuvable");
    }
}
