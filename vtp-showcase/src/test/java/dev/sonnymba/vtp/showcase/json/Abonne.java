package dev.sonnymba.vtp.showcase.json;

import dev.sonnymba.vtp.annotations.VtpEntity;

@VtpEntity
public class Abonne {
    private String nom;
    private String motDePasse;

    public String getNom() { return nom; }
    public void setNom(String nom) { this.nom = nom; }
    public String getMotDePasse() { return motDePasse; }
    public void setMotDePasse(String motDePasse) { this.motDePasse = motDePasse; }
}
