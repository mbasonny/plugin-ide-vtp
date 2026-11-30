package bench.rt;

import java.math.BigDecimal;

@dev.sonnymba.vtp.annotations.VtpEntity
public class Produit {
    private Long id;
    private String nom;
    private String code;
    private BigDecimal prix;
    private int stock;
    private boolean actif;
    private String description;
    private String ville;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getNom() { return nom; }
    public void setNom(String nom) { this.nom = nom; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public BigDecimal getPrix() { return prix; }
    public void setPrix(BigDecimal prix) { this.prix = prix; }
    public int getStock() { return stock; }
    public void setStock(int stock) { this.stock = stock; }
    public boolean isActif() { return actif; }
    public void setActif(boolean actif) { this.actif = actif; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getVille() { return ville; }
    public void setVille(String ville) { this.ville = ville; }
}
