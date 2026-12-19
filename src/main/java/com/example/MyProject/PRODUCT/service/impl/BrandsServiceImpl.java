package com.example.MyProject.PRODUCT.service.impl;

import com.example.MyProject.PRODUCT.dto.brands.BrandsRequest;
import com.example.MyProject.PRODUCT.dto.brands.BrandsResponse;
import com.example.MyProject.PRODUCT.entity.Brands;
import com.example.MyProject.PRODUCT.mapper.BrandsMapper;
import com.example.MyProject.PRODUCT.repository.BrandsRepository;
import com.example.MyProject.PRODUCT.repository.ProductRepository;
import com.example.MyProject.PRODUCT.service.BrandsService;
import com.example.MyProject.PRODUCT.service.CatalogReadCache;
import com.example.MyProject.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class BrandsServiceImpl implements BrandsService {

    private final BrandsRepository brandsRepository;
    private final BrandsMapper brandsMapper;
    private final ProductRepository productRepository;
    @Autowired(required = false)
    private CatalogReadCache catalogReadCache;

    @Override
    public void CreateBrands(BrandsRequest brandsRequest) {
        brandsRepository.save(brandsMapper.mapToentity(brandsRequest));
        evictCache();
    }

    @Override
    public void UpdateBrands(long id, BrandsRequest brandsRequest) {
        Brands brandsnew = brandsRepository.findById(id)
                .orElseThrow(() -> new BusinessException("Thương hiệu không tồn tại"));
        brandsMapper.updateBrands(brandsRequest, brandsnew);
        brandsRepository.save(brandsnew);
        evictCache();
    }

    @Override
    public List<BrandsResponse> BrandsList() {
        if (catalogReadCache != null) {
            return catalogReadCache.getOrLoad("brands:all", this::loadBrandsFromDb);
        }
        return loadBrandsFromDb();
    }

    private List<BrandsResponse> loadBrandsFromDb() {
        return brandsRepository.findAll().stream()
                .map(brandsMapper::mapToresponse)
                .toList();
    }

    @Override
    @Transactional
    public void DeleteBrands(long id) {
        Brands brand = brandsRepository.findById(id)
                .orElseThrow(() -> new BusinessException("Thương hiệu không tồn tại hoặc đã bị xóa"));
        long productCount = productRepository.countByBrands_Id(id);
        if (productCount > 0) {
            throw new BusinessException("Thương hiệu \"" + brand.getNameBrands() + "\" đang có " + productCount
                    + " sản phẩm, hãy chuyển hoặc xóa các sản phẩm đó trước khi xóa thương hiệu.");
        }
        try {
            brandsRepository.delete(brand);
            brandsRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException("Không thể xóa thương hiệu vì vẫn còn dữ liệu liên quan.");
        }
        evictCache();
    }

    private void evictCache() {
        if (catalogReadCache != null) {
            catalogReadCache.evictAll();
        }
    }

    @Override
    public BrandsResponse searchBrands(String nameBrands) {
        return brandsMapper.mapToresponse(
                brandsRepository.findByNameBrands(nameBrands)
                        .orElseThrow(() -> new BusinessException("Thương hiệu không tồn tại"))
        );
    }
}
