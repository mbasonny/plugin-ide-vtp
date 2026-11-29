package dev.sonnymba.vtp.showcase.catalogue.domain;

import java.util.List;
import java.util.Optional;

/** Persistence port of the catalogue (framework-free). */
public interface ProduitRepository {

    Produit save(Produit produit);

    Optional<Produit> findById(long id);

    Optional<Produit> findByReference(String reference);

    List<Produit> findAll();

    boolean deleteById(long id);

    long count();
}
