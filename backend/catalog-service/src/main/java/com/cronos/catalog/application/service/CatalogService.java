package com.cronos.catalog.application.service;

import com.cronos.catalog.application.dto.BrandView;
import com.cronos.catalog.application.dto.CategoryView;
import com.cronos.catalog.application.dto.NewProduct;
import com.cronos.catalog.application.dto.PageResult;
import com.cronos.catalog.application.dto.ProductChanges;
import com.cronos.catalog.application.dto.ProductFilter;
import com.cronos.catalog.application.dto.ProductView;
import com.cronos.catalog.application.port.in.BrowseCatalogUseCase;
import com.cronos.catalog.application.port.in.ManageProductsUseCase;
import com.cronos.catalog.application.port.out.BrandRepositoryPort;
import com.cronos.catalog.application.port.out.CategoryRepositoryPort;
import com.cronos.catalog.application.port.out.ProductCriteria;
import com.cronos.catalog.application.port.out.ProductRepositoryPort;
import com.cronos.catalog.application.port.out.ProductSort;
import com.cronos.catalog.application.port.out.StockMovementRepositoryPort;
import com.cronos.catalog.domain.exception.CatalogException;
import com.cronos.catalog.domain.model.Brand;
import com.cronos.catalog.domain.model.Category;
import com.cronos.catalog.domain.model.MovementType;
import com.cronos.catalog.domain.model.Product;
import com.cronos.catalog.domain.model.StockMovement;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Catalogue use cases. Talks to the outside only through ports. */
@Service
@Transactional(readOnly = true)
public class CatalogService implements BrowseCatalogUseCase, ManageProductsUseCase {

    private final ProductRepositoryPort products;
    private final BrandRepositoryPort brands;
    private final CategoryRepositoryPort categories;
    private final StockMovementRepositoryPort movements;

    public CatalogService(ProductRepositoryPort products, BrandRepositoryPort brands,
                          CategoryRepositoryPort categories, StockMovementRepositoryPort movements) {
        this.products = products;
        this.brands = brands;
        this.categories = categories;
        this.movements = movements;
    }

    // ---- Browse (anyone)

    @Override
    public PageResult<ProductView> findProducts(ProductFilter filter, String sort, int page, int size) {
        ProductSort order = ProductSort.from(sort).orElseThrow(() ->
                CatalogException.invalid("Unknown sort. Use one of: newest, price_asc, price_desc, name"));
        return products.search(criteria(filter), order, Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE))
                .map(ProductView::of);
    }

    @Override
    public ProductView getActiveProduct(UUID id) {
        return products.findById(id).filter(Product::isAvailable).map(ProductView::of)
                .orElseThrow(() -> CatalogException.notFound("Product"));
    }

    @Override
    public List<ProductView> getFeaturedProducts() {
        return products.findFeatured().stream().map(ProductView::of).toList();
    }

    @Override
    public List<BrandView> getBrands() {
        return brands.findAll().stream().map(this::brandView).toList();
    }

    @Override
    public BrandView getBrand(String idOrSlug) {
        boolean numeric = !idOrSlug.isEmpty() && idOrSlug.chars().allMatch(Character::isDigit);
        return (numeric ? brands.findById(Long.parseLong(idOrSlug)) : brands.findBySlug(idOrSlug))
                .map(this::brandView)
                .orElseThrow(() -> CatalogException.notFound("Brand"));
    }

    @Override
    public List<CategoryView> getCategories() {
        return categories.findAll().stream()
                .map(c -> new CategoryView(c.id(), c.name(), c.description(), c.slug(), c.createdAt()))
                .toList();
    }

    // ---- Manage (administrator)

    @Override
    public PageResult<ProductView> listAll(String query, String sort, int page, int size) {
        return findProducts(ProductFilter.everything(query), sort, page, size);
    }

    @Override
    public ProductView getProduct(UUID id) {
        return products.findById(id).map(ProductView::of).orElseThrow(() -> CatalogException.notFound("Product"));
    }

    @Override
    @Transactional
    public ProductView create(NewProduct request, String actor) {
        String reference = blankToNull(request.referenceNumber());
        if (reference != null && products.existsByReferenceNumber(reference)) {
            throw CatalogException.conflict("DUPLICATE_REFERENCE", "A product with this reference number already exists");
        }
        Product product = new Product();
        product.setName(request.name().trim());
        product.setDescription(request.description());
        product.setReferenceNumber(reference);
        product.setBrand(brand(request.brandId()));
        product.setCategory(category(request.categoryId()));
        product.setPrice(request.price());
        product.setCurrency(Product.CURRENCY);
        product.setStock(request.stock() == null ? 0 : request.stock());
        product.setCaseMaterial(request.caseMaterial());
        product.setCaseDiameter(request.caseDiameter());
        product.setMovementType(request.movementType() == null ? MovementType.AUTOMATIC : movement(request.movementType()));
        product.setWaterResistance(request.waterResistance());
        product.setCrystalType(request.crystalType());
        product.setDialColor(request.dialColor());
        product.setStrapMaterial(request.strapMaterial());
        product.setPowerReserve(request.powerReserve());
        product.setImageUrl(blankToNull(request.imageUrl()));
        product.setGallery(request.gallery());
        product.setFeatured(Boolean.TRUE.equals(request.featured()));
        product.setActive(true);
        Product saved = products.save(product);
        if (saved.hasStock()) {
            movements.save(StockMovement.record(saved.getId(), saved.getStock(), saved.getStock(),
                    StockMovement.Reason.INITIAL, "Product created", actor));
        }
        return ProductView.of(saved);
    }

    @Override
    @Transactional
    public ProductView update(UUID id, ProductChanges changes) {
        Product product = products.findById(id).orElseThrow(() -> CatalogException.notFound("Product"));
        if (changes.name() != null) product.setName(changes.name().trim());
        if (changes.description() != null) product.setDescription(changes.description());
        if (changes.referenceNumber() != null) product.setReferenceNumber(blankToNull(changes.referenceNumber()));
        if (changes.brandId() != null) product.setBrand(brand(changes.brandId()));
        if (changes.categoryId() != null) product.setCategory(category(changes.categoryId()));
        if (changes.price() != null) product.setPrice(changes.price());
        if (changes.caseMaterial() != null) product.setCaseMaterial(changes.caseMaterial());
        if (changes.caseDiameter() != null) product.setCaseDiameter(changes.caseDiameter());
        if (changes.movementType() != null) product.setMovementType(movement(changes.movementType()));
        if (changes.waterResistance() != null) product.setWaterResistance(changes.waterResistance());
        if (changes.crystalType() != null) product.setCrystalType(changes.crystalType());
        if (changes.dialColor() != null) product.setDialColor(changes.dialColor());
        if (changes.strapMaterial() != null) product.setStrapMaterial(changes.strapMaterial());
        if (changes.powerReserve() != null) product.setPowerReserve(changes.powerReserve());
        if (changes.imageUrl() != null) product.setImageUrl(blankToNull(changes.imageUrl()));
        if (changes.gallery() != null) product.setGallery(changes.gallery());
        if (changes.featured() != null) product.setFeatured(changes.featured());
        if (changes.active() != null) product.setActive(changes.active());
        return ProductView.of(products.save(product));
    }

    // ---- Helpers

    private ProductCriteria criteria(ProductFilter f) {
        MovementType movement = f.movementType() == null || f.movementType().isBlank() ? null : movement(f.movementType());
        String text = f.query() == null || f.query().isBlank() ? null : f.query().trim();
        return new ProductCriteria(text, f.brandId(), f.categoryId(), f.minPrice(), f.maxPrice(), movement,
                f.featured(), f.includeInactive());
    }

    private static MovementType movement(String value) {
        try {
            return MovementType.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw CatalogException.invalid("Unknown movement type");
        }
    }

    private Brand brand(Long id) {
        return brands.findById(id).orElseThrow(() -> CatalogException.invalid("Unknown brand"));
    }

    private Category category(Long id) {
        return categories.findById(id).orElseThrow(() -> CatalogException.invalid("Unknown category"));
    }

    private BrandView brandView(Brand b) {
        return new BrandView(b.id(), b.name(), b.slug(), b.description(), b.story(), b.imageUrl(), b.country(),
                products.countActiveByBrand(b.id()));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
