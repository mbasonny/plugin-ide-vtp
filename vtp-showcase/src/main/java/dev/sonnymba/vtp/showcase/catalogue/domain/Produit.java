package dev.sonnymba.vtp.showcase.catalogue.domain;

import dev.sonnymba.vtp.annotations.VtpEntity;
import dev.sonnymba.vtp.annotations.VtpSensitive;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Mutable catalogue entity. Pure Java: no JPA, no Lombok. The Bean Validation constraints
 * are copied by the VTP processor onto every projection that carries the field.
 */
@VtpEntity
public class Produit {

    private Long id;

    @NotBlank
    @Pattern(regexp = "[A-Z]{3}-\\d{3}", message = "format attendu : ABC-123")
    private String reference;

    @NotBlank
    @Size(max = 80)
    private String nom;

    @Size(max = 500)
    private String description;

    private Categorie categorie;

    @Size(max = 60)
    private String origine;

    @DecimalMin("0.0")
    private BigDecimal prixAchat;

    @DecimalMin("0.0")
    private BigDecimal prixVente;

    @PositiveOrZero
    private Integer stock;

    /** Negotiated with the supplier: must never leave the domain. */
    @VtpSensitive
    private BigDecimal margeNegociee;

    /** Supplier portal secret: blacklisted by name. */
    private String motDePasseFournisseur;

    private Instant createdAt;
    private Instant updatedAt;

    public Produit() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getReference() { return reference; }
    public void setReference(String reference) { this.reference = reference; }
    public String getNom() { return nom; }
    public void setNom(String nom) { this.nom = nom; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Categorie getCategorie() { return categorie; }
    public void setCategorie(Categorie categorie) { this.categorie = categorie; }
    public String getOrigine() { return origine; }
    public void setOrigine(String origine) { this.origine = origine; }
    public BigDecimal getPrixAchat() { return prixAchat; }
    public void setPrixAchat(BigDecimal prixAchat) { this.prixAchat = prixAchat; }
    public BigDecimal getPrixVente() { return prixVente; }
    public void setPrixVente(BigDecimal prixVente) { this.prixVente = prixVente; }
    public Integer getStock() { return stock; }
    public void setStock(Integer stock) { this.stock = stock; }
    public BigDecimal getMargeNegociee() { return margeNegociee; }
    public void setMargeNegociee(BigDecimal margeNegociee) { this.margeNegociee = margeNegociee; }
    public String getMotDePasseFournisseur() { return motDePasseFournisseur; }
    public void setMotDePasseFournisseur(String motDePasseFournisseur) { this.motDePasseFournisseur = motDePasseFournisseur; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
