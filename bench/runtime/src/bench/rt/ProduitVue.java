package bench.rt;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** The hand-written equivalent: a record and its static mapping methods. */
public record ProduitVue(String nom, String code, BigDecimal prix, int stock, boolean actif) {

    public static ProduitVue of(Produit source) {
        if (source == null) {
            return null;
        }
        return new ProduitVue(source.getNom(), source.getCode(), source.getPrix(), source.getStock(), source.isActif());
    }

    public static List<ProduitVue> ofAll(List<Produit> sources) {
        List<ProduitVue> out = new ArrayList<>(sources.size());
        for (Produit p : sources) {
            out.add(of(p));
        }
        return out;
    }
}
