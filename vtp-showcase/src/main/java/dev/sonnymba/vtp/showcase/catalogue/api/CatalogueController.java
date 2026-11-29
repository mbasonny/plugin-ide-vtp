package dev.sonnymba.vtp.showcase.catalogue.api;

import dev.sonnymba.vtp.showcase.catalogue.CatalogueService;
import dev.sonnymba.vtp.showcase.catalogue.domain.Categorie;
import dev.sonnymba.vtp.showcase.catalogue.domain.DTOProduitDescriptionPrix_venteStock;
import dev.sonnymba.vtp.showcase.catalogue.domain.DTOProduitNomPrix_vente;
import dev.sonnymba.vtp.showcase.catalogue.domain.ProduitCatalogue;
import dev.sonnymba.vtp.showcase.catalogue.domain.ProduitCreation;
import dev.sonnymba.vtp.showcase.catalogue.domain.ProduitDetail;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** HTTP concerns only (validation, status codes); business logic lives in {@link CatalogueService}. */
@RestController
@RequestMapping("/api/produits")
@Tag(name = "Catalogue", description = "REST API written with generated projections (no hand-written DTO, no mapper)")
public class CatalogueController {

    private final CatalogueService service;

    public CatalogueController(CatalogueService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "List the catalogue", description = "Projection ProduitCatalogue = DTOProduitIdReferenceNomCategoriePrix_venteStock")
    public List<ProduitCatalogue> catalogue(@RequestParam(required = false) Categorie categorie) {
        return service.catalogue(categorie);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Product detail", description = "Projection ProduitDetail; sensitive fields (margeNegociee, motDePasseFournisseur) cannot be projected")
    public ProduitDetail detail(@PathVariable long id) {
        return service.detail(id);
    }

    @GetMapping("/{id}/etiquette")
    @Operation(summary = "Price tag", description = "Projection DTOProduitNomPrix_vente, declared by its name only")
    public DTOProduitNomPrix_vente etiquette(@PathVariable long id) {
        return service.etiquette(id);
    }

    @PostMapping
    @Operation(summary = "Create a product", description = "ProduitCreation.toEntity(); constraints copied from the entity are validated")
    public ResponseEntity<ProduitDetail> creer(@Valid @RequestBody ProduitCreation creation) {
        ProduitDetail created = service.creer(creation);
        return ResponseEntity.created(URI.create("/api/produits/" + created.id())).body(created);
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Targeted update", description = "DTOProduitDescriptionPrix_venteStock.merge(): null fields are left unchanged, id and createdAt are protected")
    public ProduitDetail mettreAJour(@PathVariable long id, @Valid @RequestBody DTOProduitDescriptionPrix_venteStock modification) {
        return service.mettreAJour(id, modification);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a product")
    public ResponseEntity<Void> supprimer(@PathVariable long id) {
        service.supprimer(id);
        return ResponseEntity.noContent().build();
    }
}
