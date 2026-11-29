package dev.sonnymba.vtp.sample.domain;

import dev.sonnymba.vtp.annotations.VtpEntity;
import java.time.LocalDateTime;

/** Mutable domain entity: no JPA, no Lombok, no framework. */
@VtpEntity
public class Client {

    private Long id;
    private String nom;
    private String prenom;
    private String email;
    private String telephone;
    private String ville;
    private boolean actif = true;
    /** Blacklisted automatically (contains "motDePasse"). */
    private String motDePasse;
    /** Blacklisted through -Avtp.blacklist=numeroCarte in the pom. */
    private String numeroCarte;
    /** Protected automatically: never written by toEntity() / merge(). */
    private LocalDateTime dateCreation;

    public Client() {
    }

    public Client(Long id, String nom, String prenom, String email, String telephone, String ville) {
        this.id = id;
        this.nom = nom;
        this.prenom = prenom;
        this.email = email;
        this.telephone = telephone;
        this.ville = ville;
        this.dateCreation = LocalDateTime.of(2026, 1, 15, 9, 30);
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getNom() { return nom; }
    public void setNom(String nom) { this.nom = nom; }
    public String getPrenom() { return prenom; }
    public void setPrenom(String prenom) { this.prenom = prenom; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getTelephone() { return telephone; }
    public void setTelephone(String telephone) { this.telephone = telephone; }
    public String getVille() { return ville; }
    public void setVille(String ville) { this.ville = ville; }
    public boolean isActif() { return actif; }
    public void setActif(boolean actif) { this.actif = actif; }
    public String getMotDePasse() { return motDePasse; }
    public void setMotDePasse(String motDePasse) { this.motDePasse = motDePasse; }
    public String getNumeroCarte() { return numeroCarte; }
    public void setNumeroCarte(String numeroCarte) { this.numeroCarte = numeroCarte; }
    public LocalDateTime getDateCreation() { return dateCreation; }
    public void setDateCreation(LocalDateTime dateCreation) { this.dateCreation = dateCreation; }
}
