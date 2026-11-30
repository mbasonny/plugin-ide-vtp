package bench.rt;

/** Proves that nothing from VTP is needed, or even loadable, at runtime. */
public final class NoVtpAtRuntime {
    public static void main(String[] args) throws Exception {
        for (String name : new String[] {"dev.sonnymba.vtp.annotations.VtpEntity", "dev.sonnymba.vtp.processor.VtpProcessor"}) {
            try {
                Class.forName(name);
                System.out.println("FOUND on the runtime classpath: " + name);
                System.exit(1);
            } catch (ClassNotFoundException expected) {
                System.out.println("absent at runtime: " + name);
            }
        }
        System.out.println("Produit runtime annotations: " + Produit.class.getAnnotations().length);
        System.out.println(DTOProduitNomCodePrixStockActif.of(new Produit()));
    }
}
