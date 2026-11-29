package dev.sonnymba.vtp.sample.domain;

import dev.sonnymba.vtp.annotations.VtpEntity;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@VtpEntity
public class Commande {

    private Long id;
    private String numero;
    private Long clientId;
    private BigDecimal montantTotal = BigDecimal.ZERO;
    private StatutCommande statut = StatutCommande.BROUILLON;
    private LocalDateTime createdAt = LocalDateTime.of(2026, 2, 1, 10, 0);

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getNumero() { return numero; }
    public void setNumero(String numero) { this.numero = numero; }
    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }
    public BigDecimal getMontantTotal() { return montantTotal; }
    public void setMontantTotal(BigDecimal montantTotal) { this.montantTotal = montantTotal; }
    public StatutCommande getStatut() { return statut; }
    public void setStatut(StatutCommande statut) { this.statut = statut; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
