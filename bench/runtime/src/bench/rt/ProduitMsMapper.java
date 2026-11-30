package bench.rt;

import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.factory.Mappers;

@Mapper
public interface ProduitMsMapper {
    ProduitMsMapper INSTANCE = Mappers.getMapper(ProduitMsMapper.class);

    ProduitMs of(Produit source);

    List<ProduitMs> ofAll(List<Produit> sources);
}
