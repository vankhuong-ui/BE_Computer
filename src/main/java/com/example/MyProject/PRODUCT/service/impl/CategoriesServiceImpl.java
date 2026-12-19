package com.example.MyProject.PRODUCT.service.impl;

import com.example.MyProject.PRODUCT.dto.categories.CategoriesRequest;
import com.example.MyProject.PRODUCT.dto.categories.CategoriesResponse;
import com.example.MyProject.PRODUCT.entity.Categories;
import com.example.MyProject.PRODUCT.mapper.CategoriesMapper;
import com.example.MyProject.PRODUCT.repository.CategoriesRepository;
import com.example.MyProject.PRODUCT.repository.ProductRepository;
import com.example.MyProject.PRODUCT.service.CatalogReadCache;
import com.example.MyProject.PRODUCT.service.CategoriesService;
import com.example.MyProject.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CategoriesServiceImpl implements CategoriesService {

    private final CategoriesRepository categoriesRepository;
    private final CategoriesMapper categoriesMapper;
    private final ProductRepository productRepository;
    @Autowired(required = false)
    private CatalogReadCache catalogReadCache;

    @Override
    public void createCategories(CategoriesRequest categoriesRequest) {
        Categories entity = categoriesMapper.mapToentity(categoriesRequest);
        if (entity.getGroupType() == null || entity.getGroupType().isBlank()) {
            entity.setGroupType("LAPTOP");
        }
        categoriesRepository.save(entity);
        evictCache();
    }

    @Override
    public void updateCategories(Long id, CategoriesRequest categoriesRequest) {
        Categories categories = categoriesRepository.findById(id)
                .orElseThrow(() -> new BusinessException("Danh mục không tồn tại"));
        categoriesMapper.updateCategories(categoriesRequest, categories);
        if (categoriesRequest.groupType() != null && !categoriesRequest.groupType().isBlank()) {
            categories.setGroupType(categoriesRequest.groupType().trim().toUpperCase());
        } else if (categories.getGroupType() == null || categories.getGroupType().isBlank()) {
            categories.setGroupType("LAPTOP");
        }
        categoriesRepository.save(categories);
        evictCache();
    }

    @Override
    public List<CategoriesResponse> showCategories() {
        if (catalogReadCache != null) {
            return catalogReadCache.getOrLoad("categories:all", this::loadCategoriesFromDb);
        }
        return loadCategoriesFromDb();
    }

    private List<CategoriesResponse> loadCategoriesFromDb() {
        List<Categories> listCategories = categoriesRepository.findAll();
        List<CategoriesResponse> categoriesResponseList = new ArrayList<>();
        for (Categories cate : listCategories) {
            categoriesResponseList.add(categoriesMapper.mapTorespon(cate));
        }
        return List.copyOf(categoriesResponseList);
    }

    @Override
    @Transactional
    public void deleteCategories(Long id) {
        Categories category = categoriesRepository.findById(id)
                .orElseThrow(() -> new BusinessException("Danh mục không tồn tại hoặc đã bị xóa"));
        long productCount = productRepository.countByCategories_Id(id);
        if (productCount > 0) {
            throw new BusinessException("Danh mục \"" + category.getNameCategories() + "\" đang có " + productCount
                    + " sản phẩm, hãy chuyển hoặc xóa các sản phẩm đó trước khi xóa danh mục.");
        }
        try {
            categoriesRepository.delete(category);
            categoriesRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException("Không thể xóa danh mục vì vẫn còn dữ liệu liên quan.");
        }
        evictCache();
    }

    private void evictCache() {
        if (catalogReadCache != null) {
            catalogReadCache.evictAll();
        }
    }
}
