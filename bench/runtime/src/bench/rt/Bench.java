package bench.rt;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Hand-rolled microbenchmark (JMH is not required to run it): one JVM per variant and fork,
 * 5 warm-up iterations then 10 measured iterations of about 1 s each, results consumed by a sink.
 * Usage: java -cp out bench.rt.Bench vtp|handwritten|mapstruct
 */
public final class Bench {

    static volatile int sink;

    public static void main(String[] args) {
        String variant = args[0];
        List<Produit> produits = new ArrayList<>();
        for (int i = 0; i < 1_000; i++) {
            Produit p = new Produit();
            p.setId((long) i);
            p.setNom("Produit " + i);
            p.setCode("P-" + i);
            p.setPrix(BigDecimal.valueOf(i, 2));
            p.setStock(i % 50);
            p.setActif(i % 3 == 0);
            p.setVille("Douala");
            produits.add(p);
        }
        Function<List<Produit>, List<?>> ofAll = switch (variant) {
            case "vtp" -> DTOProduitNomCodePrixStockActif::ofAll;
            case "handwritten" -> ProduitVue::ofAll;
            case "mapstruct" -> ProduitMsMapper.INSTANCE::ofAll;
            default -> throw new IllegalArgumentException(variant);
        };
        Function<Produit, Object> of = switch (variant) {
            case "vtp" -> DTOProduitNomCodePrixStockActif::of;
            case "handwritten" -> ProduitVue::of;
            default -> ProduitMsMapper.INSTANCE::of;
        };
        double[] single = new double[10];
        double[] list = new double[10];
        for (int it = -5; it < 10; it++) {
            double s = measure(() -> {
                int h = 0;
                for (Produit p : produits) {
                    h += of.apply(p).hashCode();
                }
                sink = h;
            }, produits.size());
            double l = measure(() -> sink = ofAll.apply(produits).size(), 1);
            if (it >= 0) {
                single[it] = s;
                list[it] = l;
            }
        }
        System.out.printf("%s of()+hashCode ns/op %.2f +- %.2f | ofAll(1000) us/op %.2f +- %.2f%n", variant,
                mean(single), stdev(single), mean(list) / 1000, stdev(list) / 1000);
    }

    /** Runs {@code body} repeatedly for about one second; returns nanoseconds per operation. */
    private static double measure(Runnable body, int opsPerCall) {
        long calls = 0;
        long start = System.nanoTime();
        long end = start + 1_000_000_000L;
        long now;
        do {
            for (int i = 0; i < 100; i++) {
                body.run();
            }
            calls += 100;
            now = System.nanoTime();
        } while (now < end);
        return (double) (now - start) / (calls * opsPerCall);
    }

    private static double mean(double[] v) {
        double s = 0;
        for (double d : v) {
            s += d;
        }
        return s / v.length;
    }

    private static double stdev(double[] v) {
        double m = mean(v);
        double s = 0;
        for (double d : v) {
            s += (d - m) * (d - m);
        }
        return Math.sqrt(s / (v.length - 1));
    }
}
