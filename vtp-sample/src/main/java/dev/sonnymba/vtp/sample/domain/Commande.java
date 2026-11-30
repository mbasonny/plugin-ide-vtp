package dev.sonnymba.vtp.sample.domain;

import dev.sonnymba.vtp.annotations.VtpEntity;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Order with JPA-style associations, without JPA: {@code client} plays the role of a
 * {@code @ManyToOne} and {@code lignes} of a {@code @OneToMany}. VTP detects them by type
 * (both are {@code @VtpEntity}) and refuses to copy them raw into a projection.
 */
@VtpEntity
public class Commande {

    private Long id;
    private String numero;
    private Client client;
    private List<LigneCommande> lignes = new ArrayList<>();
    private BigDecimal montantTotal = BigDecimal.ZERO;
    private StatutCommande statut = StatutCommande.BROUILLON;
    private LocalDateTime createdAt = LocalDateTime.of(2026, 2, 1, 10, 0);

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getNumero() { return numero; }
    public void setNumero(String numero) { this.numero = numero; }
    public Client getClient() { return client; }
    public void setClient(Client client) { this.client = client; }
    public List<LigneCommande> getLignes() { return lignes; }
    public void setLignes(List<LigneCommande> lignes) { this.lignes = lignes; }
    public BigDecimal getMontantTotal() { return montantTotal; }
    public void setMontantTotal(BigDecimal montantTotal) { this.montantTotal = montantTotal; }
    public StatutCommande getStatut() { return statut; }
    public void setStatut(StatutCommande statut) { this.statut = statut; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
