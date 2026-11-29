package dev.sonnymba.vtp.showcase.catalogue;

import dev.sonnymba.vtp.showcase.catalogue.domain.Categorie;
import dev.sonnymba.vtp.showcase.catalogue.domain.DTOProduitDescriptionPrix_venteStock;
import dev.sonnymba.vtp.showcase.catalogue.domain.DTOProduitNomPrix_vente;
import dev.sonnymba.vtp.showcase.catalogue.domain.Produit;
import dev.sonnymba.vtp.showcase.catalogue.domain.ProduitCatalogue;
import dev.sonnymba.vtp.showcase.catalogue.domain.ProduitCreation;
import dev.sonnymba.vtp.showcase.catalogue.domain.ProduitDetail;
import dev.sonnymba.vtp.showcase.catalogue.domain.ProduitRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Business orchestration. Every DTO used here exists only by its name (or its alias):
 * the records and their mapping code are generated at compile time.
 */
@Service
public class CatalogueService {

    private final ProduitRepository repository;
    private final Clock clock;

    public CatalogueService(ProduitRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public List<ProduitCatalogue> catalogue(Categorie categorie) {
        List<Produit> produits = repository.findAll().stream()
                .filter(p -> categorie == null || p.getCategorie() == categorie)
                .toList();
        return ProduitCatalogue.ofAll(produits);
    }

    public ProduitDetail detail(long id) {
        return ProduitDetail.of(charger(id));
    }

    /** The specification example: a price tag declared by its name only. */
    public DTOProduitNomPrix_vente etiquette(long id) {
        return DTOProduitNomPrix_vente.of(charger(id));
    }

    public ProduitDetail creer(ProduitCreation creation) {
        repository.findByReference(creation.reference()).ifPresent(p -> {
            throw new ReferenceDejaUtiliseeException(creation.reference());
        });
        Produit produit = creation.toEntity();
        Instant now = clock.instant();
        produit.setCreatedAt(now);
        produit.setUpdatedAt(now);
        return ProduitDetail.of(repository.save(produit));
    }

    /** Targeted update (merge pattern): only description, sale price and stock can change. */
    public ProduitDetail mettreAJour(long id, DTOProduitDescriptionPrix_venteStock modification) {
        Produit produit = modification.merge(charger(id));
        produit.setUpdatedAt(clock.instant());
        return ProduitDetail.of(repository.save(produit));
    }

    public void supprimer(long id) {
        if (!repository.deleteById(id)) {
            throw new ProduitIntrouvableException(id);
        }
    }

    private Produit charger(long id) {
        return repository.findById(id).orElseThrow(() -> new ProduitIntrouvableException(id));
    }
}
