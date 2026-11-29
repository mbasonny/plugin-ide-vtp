package dev.sonnymba.vtp.sample.domain;

import dev.sonnymba.vtp.annotations.VtpEntity;
import java.math.BigDecimal;

/** "LigneCommande" wins over "Commande" thanks to longest-prefix matching. */
@VtpEntity
public class LigneCommande {

    private Long id;
    private String designation;
    private int quantite;
    private BigDecimal prixUnitaire;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getDesignation() { return designation; }
    public void setDesignation(String designation) { this.designation = designation; }
    public int getQuantite() { return quantite; }
    public void setQuantite(int quantite) { this.quantite = quantite; }
    public BigDecimal getPrixUnitaire() { return prixUnitaire; }
    public void setPrixUnitaire(BigDecimal prixUnitaire) { this.prixUnitaire = prixUnitaire; }

    public BigDecimal total() {
        return prixUnitaire == null ? BigDecimal.ZERO : prixUnitaire.multiply(BigDecimal.valueOf(quantite));
    }
}
