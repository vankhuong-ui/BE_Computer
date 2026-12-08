package com.example.MyProject.PRODUCT.service.impl;

import com.example.MyProject.PRODUCT.dto.inventory.InventoryRequest;
import com.example.MyProject.PRODUCT.dto.inventory.InventoryResponse;
import com.example.MyProject.PRODUCT.dto.inventory.InventoryResponseUser;
import com.example.MyProject.PRODUCT.entity.Branch;
import com.example.MyProject.PRODUCT.entity.Inventory;
import com.example.MyProject.PRODUCT.entity.Products;
import com.example.MyProject.PRODUCT.mapper.InventoryMapper;
import com.example.MyProject.PRODUCT.repository.InventoryRepository;
import com.example.MyProject.PRODUCT.repository.ProductRepository;
import com.example.MyProject.PRODUCT.service.BranchService;
import com.example.MyProject.PRODUCT.service.CatalogReadCache;
import com.example.MyProject.PRODUCT.service.InventoryService;
import com.example.MyProject.common.exception.BusinessException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
public class InventoryServiceImpl implements InventoryService {

    private final ProductRepository productRepository;
    private final InventoryRepository inventoryRepository;
    private final InventoryMapper inventoryMapper;
    private final BranchService branchService;
    @Autowired(required = false)
    private CatalogReadCache catalogReadCache;

    @Autowired
    public InventoryServiceImpl(
            ProductRepository productRepository,
            InventoryRepository inventoryRepository,
            InventoryMapper inventoryMapper,
            BranchService branchService
    ) {
        this.productRepository = productRepository;
        this.inventoryRepository = inventoryRepository;
        this.inventoryMapper = inventoryMapper;
        this.branchService = branchService;
    }

    public InventoryServiceImpl(
            ProductRepository productRepository,
            InventoryRepository inventoryRepository,
            InventoryMapper inventoryMapper
    ) {
        this(productRepository, inventoryRepository, inventoryMapper, null);
    }

    @Override
    @Transactional
    public void createInventory(InventoryRequest req) {
        if (req.productId() == null) {
            throw new BusinessException("Vui lòng chọn sản phẩm");
        }
        if (req.soluong() < 0) {
            throw new BusinessException("Số lượng tồn kho không được âm");
        }
        Products product = productRepository.findById(req.productId())
                .orElseThrow(() -> new BusinessException("Sản phẩm không tồn tại"));

        Branch primaryBranch = resolvePrimaryBranch();
        Optional<Inventory> existing = primaryBranch != null && primaryBranch.getId() != null
                ? inventoryRepository.findByProducts_IdAndBranch_Id(product.getId(), primaryBranch.getId())
                : inventoryRepository.findByProducts_Id(product.getId());

        if (existing.isPresent()) {
            Inventory inv = existing.get();
            inv.setSoluong(Math.max(0, inv.getSoluong()) + req.soluong());
            inventoryRepository.save(inv);
            evictCache();
            return;
        }

        Inventory inv = new Inventory();
        inv.setProducts(product);
        inv.setBranch(primaryBranch);
        inv.setSoluong(req.soluong());
        inv.setSelled(0);
        inventoryRepository.save(inv);
        evictCache();
    }

    @Override
    @Transactional
    public void upsertExactStockByProduct(Products product, int exactStock) {
        if (product == null || product.getId() == null) return;
        int safeQty = Math.max(0, exactStock);
        Branch primaryBranch = resolvePrimaryBranch();
        Optional<Inventory> existing = primaryBranch != null && primaryBranch.getId() != null
                ? inventoryRepository.findByProducts_IdAndBranch_Id(product.getId(), primaryBranch.getId())
                : inventoryRepository.findByProducts_Id(product.getId());

        Inventory inv = existing.orElseGet(() -> {
            Inventory created = new Inventory();
            created.setProducts(product);
            created.setBranch(primaryBranch);
            created.setSelled(0);
            return created;
        });
        inv.setSoluong(safeQty);
        inventoryRepository.save(inv);
        evictCache();
    }

    @Override
    @Transactional
    public void updateSoluong(Long id, int luongnhap) {
        if (luongnhap <= 0) {
            throw new BusinessException("Số lượng nhập thêm phải lớn hơn 0");
        }
        Inventory inventory = inventoryRepository.findById(id)
                .orElseThrow(() -> new BusinessException("Bản ghi tồn kho không tồn tại"));
        inventory.setSoluong(Math.max(0, inventory.getSoluong()) + luongnhap);
        inventoryRepository.save(inventory);
        evictCache();
    }

    @Override
    @Transactional
    public void adjustSoluong(Long id, int exactSoluong) {
        if (exactSoluong < 0) {
            throw new BusinessException("Số lượng kiểm kê thực tế không được âm");
        }
        Inventory inventory = inventoryRepository.findById(id)
                .orElseThrow(() -> new BusinessException("Bản ghi tồn kho không tồn tại"));
        inventory.setSoluong(exactSoluong);
        inventoryRepository.save(inventory);
        evictCache();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<InventoryResponse> showInventory(String keyword, String stockState, Pageable pageable) {
        String keywordPattern = (keyword != null && !keyword.isBlank())
                ? "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%"
                : "";
        String normalizedState = (stockState != null && !stockState.isBlank() && !"ALL".equalsIgnoreCase(stockState.trim()))
                ? stockState.trim().toUpperCase(Locale.ROOT)
                : "";
        Page<Inventory> page = inventoryRepository.searchWarehouseInventory(
                keywordPattern,
                normalizedState,
                pageable
        );
        return page.map(inventoryMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public InventoryResponse searchInventory(String nameProduct) {
        String keywordPattern = (nameProduct != null && !nameProduct.isBlank())
                ? "%" + nameProduct.trim().toLowerCase(Locale.ROOT) + "%"
                : "";
        List<Inventory> list = inventoryRepository.searchWarehouseInventory(
                keywordPattern, "", Pageable.ofSize(1)
        ).getContent();
        if (list.isEmpty()) {
            throw new BusinessException("Không tìm thấy tồn kho cho sản phẩm: " + nameProduct);
        }
        return inventoryMapper.toResponse(list.get(0));
    }

    @Override
    @Transactional(readOnly = true)
    public InventoryResponseUser detailInventory(Long productId) {
        Products product = productRepository.findById(productId)
                .orElseThrow(() -> new BusinessException("Sản phẩm không tồn tại"));

        List<Inventory> activeRows = inventoryRepository.findByProducts_IdIn(List.of(productId));
        int qty = activeRows.stream().mapToInt(i -> Math.max(0, i.getSoluong())).sum();
        Long invId = activeRows.isEmpty() ? productId : activeRows.get(0).getId();

        return new InventoryResponseUser(invId, product.getId(), product.getNameProduct(), qty > 0);
    }

    @Override
    @Transactional
    public void allocateStockForOrder(Products product, int quantity) {
        Branch primaryBranch = resolvePrimaryBranch();
        Long branchId = primaryBranch != null ? primaryBranch.getId() : null;
        int updatedRows = branchId != null
                ? inventoryRepository.decreaseProductStockAtBranch(product.getId(), branchId, quantity)
                : 0;
        if (updatedRows == 0) {
            int avail = (branchId != null
                    ? inventoryRepository.findByProducts_IdAndBranch_Id(product.getId(), branchId)
                    : inventoryRepository.findByProducts_Id(product.getId()))
                    .map(i -> Math.max(0, i.getSoluong()))
                    .orElse(0);
            throw new BusinessException(
                    "Sản phẩm \"" + product.getNameProduct() + "\" hiện chỉ còn " + avail + " máy trong kho, không đủ số lượng (" + quantity + ")."
            );
        }
        evictCache();
    }

    @Override
    @Transactional
    public void restoreStock(Long productId, int quantity) {
        if (productId == null || quantity <= 0) {
            return;
        }
        Branch primaryBranch = resolvePrimaryBranch();
        Long branchId = primaryBranch != null ? primaryBranch.getId() : null;
        int updatedRows = branchId != null
                ? inventoryRepository.increaseProductStockAtBranch(productId, branchId, quantity)
                : 0;
        if (updatedRows == 0) {
            productRepository.findById(productId).ifPresent(p -> upsertExactStockByProduct(p, quantity));
        }
        evictCache();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Inventory> findInventoriesByProductIds(List<Long> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return Collections.emptyList();
        }
        return inventoryRepository.findByProducts_IdIn(productIds);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Inventory> findAllInventories() {
        return inventoryRepository.findAllWithProducts();
    }

    private Branch resolvePrimaryBranch() {
        return branchService != null ? branchService.getPrimaryBranch() : null;
    }

    private void evictCache() {
        if (catalogReadCache != null) {
            catalogReadCache.evictAll();
        }
    }
}
