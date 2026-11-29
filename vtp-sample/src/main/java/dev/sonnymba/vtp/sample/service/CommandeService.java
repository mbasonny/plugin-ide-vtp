package dev.sonnymba.vtp.sample.service;

import dev.sonnymba.vtp.sample.domain.Commande;
import dev.sonnymba.vtp.sample.domain.DTOCommandeNumeroMontant_totalStatut;
import dev.sonnymba.vtp.sample.domain.DTOLigneCommandeDesignationQuantitePrix_unitaire;
import dev.sonnymba.vtp.sample.domain.LigneCommande;
import java.math.BigDecimal;
import java.util.List;

/** Shows compound fields (Montant_total, Prix_unitaire) and multi-word entities (LigneCommande). */
public class CommandeService {

    public DTOCommandeNumeroMontant_totalStatut recapitulatif(Commande commande, List<LigneCommande> lignes) {
        BigDecimal total = lignes.stream().map(LigneCommande::total).reduce(BigDecimal.ZERO, BigDecimal::add);
        commande.setMontantTotal(total);
        return DTOCommandeNumeroMontant_totalStatut.of(commande);
    }

    public List<DTOLigneCommandeDesignationQuantitePrix_unitaire> lignes(List<LigneCommande> lignes) {
        return DTOLigneCommandeDesignationQuantitePrix_unitaire.ofAll(lignes);
    }
}
