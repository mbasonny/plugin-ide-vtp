package dev.sonnymba.vtp.showcase.catalogue;

import dev.sonnymba.vtp.showcase.catalogue.domain.Categorie;
import dev.sonnymba.vtp.showcase.catalogue.domain.Produit;
import dev.sonnymba.vtp.showcase.catalogue.domain.ProduitRepository;
import java.math.BigDecimal;
import java.time.Instant;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Seeds a fictional catalogue of Cameroonian and Québec products (all data is made up). */
@Component
@ConditionalOnProperty(name = "vtp.demo.seed", havingValue = "true", matchIfMissing = true)
public class DemoCatalogueSeeder implements ApplicationRunner {

    private final ProduitRepository repository;

    public DemoCatalogueSeeder(ProduitRepository repository) {
        this.repository = repository;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (repository.count() > 0) {
            return;
        }
        add("EPI-001", "Poivre blanc de Penja", "Poivre IGP du Moungo, séché au soleil, grain entier 250 g.", Categorie.EPICES, "Penja, Cameroun", "3200", "5900", 140);
        add("CAF-002", "Café arabica de l'Ouest", "Torréfaction moyenne, notes de cacao et d'agrumes, 1 kg.", Categorie.CAFE_CACAO, "Dschang, Cameroun", "6100", "9800", 62);
        add("MIE-003", "Miel blanc d'Oku", "Miel cristallisé des forêts d'altitude du Nord-Ouest, 500 g.", Categorie.MIEL, "Oku, Cameroun", "4200", "7500", 35);
        add("CAC-004", "Fèves de cacao fermentées", "Lot artisanal pour chocolatiers, 2 kg.", Categorie.CAFE_CACAO, "Mbalmayo, Cameroun", "5400", "8900", 48);
        add("BOI-005", "Jus de foléré (bissap)", "Infusion d'hibiscus pressée à froid, 75 cl.", Categorie.BOISSONS, "Garoua, Cameroun", "800", "1500", 210);
        add("ERA-006", "Sirop d'érable ambré", "Récolte de printemps, goût riche, 540 ml.", Categorie.ERABLE, "Lac-Saint-Jean, Québec", "7300", "11900", 80);
        add("ERA-007", "Beurre d'érable", "Tartinade 100 % sirop d'érable, 250 g.", Categorie.ERABLE, "Beauce, Québec", "4100", "6900", 54);
        add("ART-008", "Panier tressé Bamiléké", "Raphia teint naturellement, fait main.", Categorie.ARTISANAT, "Bafoussam, Cameroun", "9000", "16500", 12);
    }

    private void add(String reference, String nom, String description, Categorie categorie, String origine,
                     String achat, String vente, int stock) {
        Produit p = new Produit();
        p.setReference(reference);
        p.setNom(nom);
        p.setDescription(description);
        p.setCategorie(categorie);
        p.setOrigine(origine);
        p.setPrixAchat(new BigDecimal(achat));
        p.setPrixVente(new BigDecimal(vente));
        p.setStock(stock);
        p.setMargeNegociee(new BigDecimal(vente).subtract(new BigDecimal(achat)));
        p.setMotDePasseFournisseur("demo-only-not-a-secret");
        Instant created = Instant.parse("2026-09-01T12:00:00Z");
        p.setCreatedAt(created);
        p.setUpdatedAt(created);
        repository.save(p);
    }
}
