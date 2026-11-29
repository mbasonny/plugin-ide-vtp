package dev.sonnymba.vtp.showcase.catalogue;

import dev.sonnymba.vtp.annotations.VtpAlias;

/**
 * Local virtual aliases of the catalogue: readable names for long projections.
 * Equivalent of {@code using ProduitCatalogue = DTOProduitIdReferenceNomCategoriePrix_venteStock;}.
 */
@VtpAlias(name = "ProduitCatalogue", target = "DTOProduitIdReferenceNomCategoriePrix_venteStock")
@VtpAlias(name = "ProduitDetail",
        target = "DTOProduitIdReferenceNomDescriptionCategorieOriginePrix_ventePrix_achatStockCreated_atUpdated_at")
@VtpAlias(name = "ProduitCreation", target = "DTOProduitReferenceNomDescriptionCategorieOriginePrix_achatPrix_venteStock")
final class CatalogueProjections {

    private CatalogueProjections() {
    }
}
