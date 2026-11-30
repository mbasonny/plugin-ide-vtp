package dev.sonnymba.vtp.showcase.json;

import dev.sonnymba.vtp.annotations.VtpEntity;
import java.math.BigDecimal;

@VtpEntity
public class LigneFacture {
    private String libelle;
    private BigDecimal montant;
    private Facture facture; // back-reference

    public String getLibelle() { return libelle; }
    public void setLibelle(String libelle) { this.libelle = libelle; }
    public BigDecimal getMontant() { return montant; }
    public void setMontant(BigDecimal montant) { this.montant = montant; }
    public Facture getFacture() { return facture; }
    public void setFacture(Facture facture) { this.facture = facture; }
}
