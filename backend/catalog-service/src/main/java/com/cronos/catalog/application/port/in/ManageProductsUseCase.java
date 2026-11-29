package com.cronos.catalog.application.port.in;

import com.cronos.catalog.application.dto.NewProduct;
import com.cronos.catalog.application.dto.PageResult;
import com.cronos.catalog.application.dto.ProductChanges;
import com.cronos.catalog.application.dto.ProductView;

import java.util.UUID;

/** Administrator: the full list (inactive included), creating and editing products. */
public interface ManageProductsUseCase {

    PageResult<ProductView> listAll(String query, String sort, int page, int size);

    ProductView getProduct(UUID id);

    ProductView create(NewProduct product, String actor);

    ProductView update(UUID id, ProductChanges changes);
}
