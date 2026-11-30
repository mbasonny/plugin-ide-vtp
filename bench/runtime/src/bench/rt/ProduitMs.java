package bench.rt;

import java.math.BigDecimal;

public record ProduitMs(String nom, String code, BigDecimal prix, int stock, boolean actif) {
}
