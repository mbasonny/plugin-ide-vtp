package dev.sonnymba.vtp.showcase.catalogue.domain;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Repository;

/** Thread-safe in-memory adapter: the demo runs offline, without any database. */
@Repository
public class InMemoryProduitRepository implements ProduitRepository {

    private final Map<Long, Produit> store = new ConcurrentHashMap<>();
    private final AtomicLong sequence = new AtomicLong();

    @Override
    public Produit save(Produit produit) {
        if (produit.getId() == null) {
            produit.setId(sequence.incrementAndGet());
        }
        store.put(produit.getId(), produit);
        return produit;
    }

    @Override
    public Optional<Produit> findById(long id) {
        return Optional.ofNullable(store.get(id));
    }

    @Override
    public Optional<Produit> findByReference(String reference) {
        return store.values().stream().filter(p -> p.getReference().equalsIgnoreCase(reference)).findFirst();
    }

    @Override
    public List<Produit> findAll() {
        return store.values().stream().sorted(Comparator.comparing(Produit::getId)).toList();
    }

    @Override
    public boolean deleteById(long id) {
        return store.remove(id) != null;
    }

    @Override
    public long count() {
        return store.size();
    }
}
