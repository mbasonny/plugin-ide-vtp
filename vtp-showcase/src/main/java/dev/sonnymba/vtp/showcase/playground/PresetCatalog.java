package dev.sonnymba.vtp.showcase.playground;

import dev.sonnymba.vtp.showcase.playground.PlaygroundDtos.Preset;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** Ready-made examples of the playground (fictional domain). */
@Component
public class PresetCatalog {

    private static final String PRODUIT = """
            package com.boutique.catalogue;

            import dev.sonnymba.vtp.annotations.VtpEntity;
            import dev.sonnymba.vtp.annotations.VtpSensitive;
            import jakarta.validation.constraints.NotBlank;
            import jakarta.validation.constraints.PositiveOrZero;
            import java.math.BigDecimal;
            import java.time.Instant;

            @VtpEntity
            public class Produit {
                private Long id;
                @NotBlank
                private String nom;
                @PositiveOrZero
                private BigDecimal prixAchat;
                private BigDecimal prixVente;
                private Integer stock;
                @VtpSensitive
                private BigDecimal margeNegociee;
                private Instant createdAt;

                public Long getId() { return id; }
                public void setId(Long id) { this.id = id; }
                public String getNom() { return nom; }
                public void setNom(String nom) { this.nom = nom; }
                public BigDecimal getPrixAchat() { return prixAchat; }
                public void setPrixAchat(BigDecimal prixAchat) { this.prixAchat = prixAchat; }
                public BigDecimal getPrixVente() { return prixVente; }
                public void setPrixVente(BigDecimal prixVente) { this.prixVente = prixVente; }
                public Integer getStock() { return stock; }
                public void setStock(Integer stock) { this.stock = stock; }
                public BigDecimal getMargeNegociee() { return margeNegociee; }
                public Instant getCreatedAt() { return createdAt; }
                public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
            }
            """;

    private static final String UTILISATEUR = """
            package com.boutique.compte;

            import dev.sonnymba.vtp.annotations.VtpEntity;
            import java.time.LocalDate;

            @VtpEntity
            public class Utilisateur {
                private Long id;
                private String email;
                private String nomComplet;
                private String motDePasse;
                private String resetToken;
                private LocalDate dateCreation;

                public Long getId() { return id; }
                public String getEmail() { return email; }
                public void setEmail(String email) { this.email = email; }
                public String getNomComplet() { return nomComplet; }
                public void setNomComplet(String nomComplet) { this.nomComplet = nomComplet; }
                public String getMotDePasse() { return motDePasse; }
                public String getResetToken() { return resetToken; }
                public LocalDate getDateCreation() { return dateCreation; }
            }
            """;

    private static final String COMMANDE = """
            package com.boutique.vente;

            import dev.sonnymba.vtp.annotations.VtpEntity;
            import java.util.ArrayList;
            import java.util.List;

            // Associations détectées par type : Client et LigneCommande sont des @VtpEntity
            @VtpEntity
            public class Commande {
                private Long id;
                private String numero;
                private Client client;                                  // @ManyToOne
                private List<LigneCommande> lignes = new ArrayList<>(); // @OneToMany

                public Long getId() { return id; }
                public String getNumero() { return numero; }
                public void setNumero(String numero) { this.numero = numero; }
                public Client getClient() { return client; }
                public void setClient(Client client) { this.client = client; }
                public List<LigneCommande> getLignes() { return lignes; }
            }

            @VtpEntity
            class Client {
                private Long id;
                private String nom;
                private String ville;
                private String motDePasse;

                public Long getId() { return id; }
                public String getNom() { return nom; }
                public String getVille() { return ville; }
                public String getMotDePasse() { return motDePasse; }
            }

            @VtpEntity
            class LigneCommande {
                private String designation;
                private int quantite;

                public String getDesignation() { return designation; }
                public int getQuantite() { return quantite; }
            }
            """;

    private final List<Preset> presets = List.of(
            new Preset("specification", "Exemple de la spécification",
                    "DTOProduitPrix_achatNom : l'underscore cible le champ composé prixAchat.",
                    PRODUIT, """
                    package com.boutique.catalogue;

                    import java.util.List;

                    public class CatalogueService {

                        public DTOProduitPrix_achatNom lire(Produit produit) {
                            return DTOProduitPrix_achatNom.of(produit);
                        }

                        public List<DTOProduitNomPrix_venteStock> vitrine(List<Produit> produits) {
                            return DTOProduitNomPrix_venteStock.ofAll(produits);
                        }
                    }
                    """),
            new Preset("merge", "Merge sécurisé",
                    "id et createdAt sont lisibles mais jamais écrits par toEntity() ni merge().",
                    PRODUIT, """
                    package com.boutique.catalogue;

                    public class StockService {

                        public Produit reapprovisionner(Produit existant, DTOProduitIdStockCreated_at patch) {
                            // patch.id() et patch.createdAt() sont ignorés : merge() est assaini
                            return patch.merge(existant);
                        }
                    }
                    """),
            new Preset("typo", "Validation en temps réel",
                    "Un champ mal orthographié est souligné, avec une suggestion.",
                    PRODUIT, """
                    package com.boutique.catalogue;

                    public class TarifService {

                        public DTOProduitNomPrix_ventee tarif(Produit produit) {
                            return DTOProduitNomPrix_ventee.of(produit);
                        }

                        public DTOProduitNomStock disponibilite(Produit produit) {
                            return DTOProduitNomStock.of(produit);
                        }
                    }
                    """),
            new Preset("blacklist", "Liste noire",
                    "motDePasse, resetToken et les champs @VtpSensitive font échouer la compilation.",
                    UTILISATEUR, """
                    package com.boutique.compte;

                    public class CompteController {

                        public DTOUtilisateurEmailMot_de_passe exporter(Utilisateur u) {
                            return DTOUtilisateurEmailMot_de_passe.of(u);
                        }

                        public DTOUtilisateurEmailNom_complet profil(Utilisateur u) {
                            return DTOUtilisateurEmailNom_complet.of(u);
                        }
                    }
                    """),
            new Preset("alias", "Alias et registre unique",
                    "@VtpAlias donne un nom court ; réutiliser la même projection sous un autre nom est refusé.",
                    PRODUIT, """
                    package com.boutique.catalogue;

                    import dev.sonnymba.vtp.annotations.VtpAlias;
                    import java.util.List;

                    @VtpAlias(name = "Vitrine", target = "DTOProduitNomPrix_vente")
                    public class VitrineService {

                        public List<Vitrine> vitrine(List<Produit> produits) {
                            return Vitrine.ofAll(produits);
                        }

                        // Même projection, autre ordre : doublon détecté par le registre
                        public DTOProduitPrix_venteNom doublon(Produit p) {
                            return DTOProduitPrix_venteNom.of(p);
                        }
                    }
                    """),
            new Preset("relations", "Relations JPA",
                    "Client__nom aplatit une association (null-safe) ; nested projette le client et les lignes en records imbriqués.",
                    COMMANDE, """
                    package com.boutique.vente;

                    import dev.sonnymba.vtp.annotations.VtpAlias;
                    import java.util.List;

                    @VtpAlias(name = "CommandeDetail", target = "DTOCommandeNumeroClientLignes",
                              nested = {"client=DTOClientNomVille", "lignes=DTOLigneCommandeDesignationQuantite"})
                    public class CommandeService {

                        // String clientNom = client == null ? null : client.getNom()
                        public List<DTOCommandeNumeroClient__nomClient__ville> liste(List<Commande> commandes) {
                            return DTOCommandeNumeroClient__nomClient__ville.ofAll(commandes);
                        }

                        // record imbriqué DTOClientNomVille + List<DTOLigneCommandeDesignationQuantite>
                        public CommandeDetail detail(Commande commande) {
                            return CommandeDetail.of(commande);
                        }
                    }
                    """),
            new Preset("relation-brute", "Relation brute refusée",
                    "Projeter l'entité Client telle quelle est une erreur de compilation, qui propose Client__nom ou nested ; la liste noire traverse les relations.",
                    COMMANDE, """
                    package com.boutique.vente;

                    public class ExportService {

                        // Copier l'entité Client : fuite de champs, lazy loading, JSON infini -> refusé
                        public DTOCommandeNumeroClient brut(Commande c) {
                            return DTOCommandeNumeroClient.of(c);
                        }

                        // La liste noire s'applique à travers la navigation
                        public DTOCommandeNumeroClient__mot_de_passe fuite(Commande c) {
                            return DTOCommandeNumeroClient__mot_de_passe.of(c);
                        }
                    }
                    """));

    public List<Preset> all() {
        return presets;
    }

    public Optional<Preset> find(String id) {
        return presets.stream().filter(p -> p.id().equals(id)).findFirst();
    }
}
