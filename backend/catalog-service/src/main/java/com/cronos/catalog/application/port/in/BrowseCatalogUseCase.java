package com.cronos.catalog.application.port.in;

import com.cronos.catalog.application.dto.BrandView;
import com.cronos.catalog.application.dto.CategoryView;
import com.cronos.catalog.application.dto.PageResult;
import com.cronos.catalog.application.dto.ProductFilter;
import com.cronos.catalog.application.dto.ProductView;

import java.util.List;
import java.util.UUID;

/** What any visitor can do: look through the watches, brands and categories. */
public interface BrowseCatalogUseCase {

    int MAX_PAGE_SIZE = 120;

    /** sort: newest, price_asc, price_desc or name. */
    PageResult<ProductView> findProducts(ProductFilter filter, String sort, int page, int size);

    ProductView getActiveProduct(UUID id);

    List<ProductView> getFeaturedProducts();

    List<BrandView> getBrands();

    BrandView getBrand(String idOrSlug);

    List<CategoryView> getCategories();
}
