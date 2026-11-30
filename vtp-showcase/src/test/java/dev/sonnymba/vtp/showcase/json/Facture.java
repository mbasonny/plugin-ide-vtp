package dev.sonnymba.vtp.showcase.json;

import dev.sonnymba.vtp.annotations.VtpEntity;
import java.util.ArrayList;
import java.util.List;

/** Test entity with a bidirectional association, the classic JSON-recursion trap. */
@VtpEntity
public class Facture {
    private Long id;
    private String numero;
    private Abonne abonne;
    private List<LigneFacture> lignes = new ArrayList<>();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getNumero() { return numero; }
    public void setNumero(String numero) { this.numero = numero; }
    public Abonne getAbonne() { return abonne; }
    public void setAbonne(Abonne abonne) { this.abonne = abonne; }
    public List<LigneFacture> getLignes() { return lignes; }
    public void setLignes(List<LigneFacture> lignes) { this.lignes = lignes; }
}
