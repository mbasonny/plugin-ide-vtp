package dev.sonnymba.vtp.sample.service;

import dev.sonnymba.vtp.annotations.VtpAlias;
import dev.sonnymba.vtp.sample.domain.Commande;
import dev.sonnymba.vtp.sample.domain.CommandeDetail;
import dev.sonnymba.vtp.sample.domain.DTOCommandeNumeroClient__nomClient__villeMontant_total;
import dev.sonnymba.vtp.sample.domain.DTOCommandeNumeroMontant_totalStatut;
import dev.sonnymba.vtp.sample.domain.DTOLigneCommandeDesignationQuantitePrix_unitaire;
import dev.sonnymba.vtp.sample.domain.LigneCommande;
import java.math.BigDecimal;
import java.util.List;

/**
 * Shows compound fields (Montant_total, Prix_unitaire), multi-word entities (LigneCommande)
 * and associations: flattening ({@code Client__nom}) and nested projections.
 */
@VtpAlias(name = "CommandeDetail", target = "DTOCommandeNumeroStatutClientLignes",
        nested = {"client=DTOClientNomVille", "lignes=DTOLigneCommandeDesignationQuantitePrix_unitaire"})
public class CommandeService {

    public DTOCommandeNumeroMontant_totalStatut recapitulatif(Commande commande) {
        BigDecimal total = commande.getLignes().stream().map(LigneCommande::total).reduce(BigDecimal.ZERO, BigDecimal::add);
        commande.setMontantTotal(total);
        return DTOCommandeNumeroMontant_totalStatut.of(commande);
    }

    public List<DTOLigneCommandeDesignationQuantitePrix_unitaire> lignes(List<LigneCommande> lignes) {
        return DTOLigneCommandeDesignationQuantitePrix_unitaire.ofAll(lignes);
    }

    /** List view: the client is flattened into clientNom / clientVille, null-safe. */
    public List<DTOCommandeNumeroClient__nomClient__villeMontant_total> liste(List<Commande> commandes) {
        return DTOCommandeNumeroClient__nomClient__villeMontant_total.ofAll(commandes);
    }

    /** Detail view: nested client record and list of line records. */
    public CommandeDetail detail(Commande commande) {
        return CommandeDetail.of(commande);
    }
}
