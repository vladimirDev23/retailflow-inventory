package dev.retailflow.inventory.application;

import dev.retailflow.inventory.application.model.PageResult;
import dev.retailflow.inventory.application.model.ProductView;
import dev.retailflow.inventory.application.model.WarehouseView;
import dev.retailflow.inventory.domain.ConflictException;
import dev.retailflow.inventory.domain.Product;
import dev.retailflow.inventory.domain.Warehouse;
import dev.retailflow.inventory.infrastructure.persistence.ProductRepository;
import dev.retailflow.inventory.infrastructure.persistence.WarehouseRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CatalogService {

    private final WarehouseRepository warehouseRepository;
    private final ProductRepository productRepository;
    private final IdempotentExecutor idempotentExecutor;
    private final Clock clock;

    public CatalogService(
            WarehouseRepository warehouseRepository,
            ProductRepository productRepository,
            IdempotentExecutor idempotentExecutor,
            Clock clock) {
        this.warehouseRepository = warehouseRepository;
        this.productRepository = productRepository;
        this.idempotentExecutor = idempotentExecutor;
        this.clock = clock;
    }

    public WarehouseView createWarehouse(String key, String code, String name) {
        return idempotentExecutor.execute(
                "warehouses:create",
                key,
                Map.of("code", code, "name", name),
                WarehouseView.class,
                () -> doCreateWarehouse(code, name));
    }

    public ProductView createProduct(String key, String sku, String name) {
        return idempotentExecutor.execute(
                "products:create",
                key,
                Map.of("sku", sku, "name", name),
                ProductView.class,
                () -> doCreateProduct(sku, name));
    }

    @Transactional(readOnly = true)
    public PageResult<WarehouseView> listWarehouses(int page, int size) {
        return PageResult.from(
                warehouseRepository
                        .findAll(PageRequest.of(page, size, Sort.by("code").ascending()))
                        .map(WarehouseView::from));
    }

    @Transactional(readOnly = true)
    public PageResult<ProductView> listProducts(int page, int size) {
        return PageResult.from(
                productRepository
                        .findAll(PageRequest.of(page, size, Sort.by("sku").ascending()))
                        .map(ProductView::from));
    }

    private WarehouseView doCreateWarehouse(String code, String name) {
        if (warehouseRepository.existsByCodeIgnoreCase(code)) {
            throw new ConflictException(
                    "warehouse_code_exists", "Warehouse code already exists");
        }
        return WarehouseView.from(
                warehouseRepository.save(
                        Warehouse.create(code, name, Instant.now(clock))));
    }

    private ProductView doCreateProduct(String sku, String name) {
        if (productRepository.existsBySkuIgnoreCase(sku)) {
            throw new ConflictException("product_sku_exists", "Product SKU already exists");
        }
        return ProductView.from(
                productRepository.save(Product.create(sku, name, Instant.now(clock))));
    }
}

