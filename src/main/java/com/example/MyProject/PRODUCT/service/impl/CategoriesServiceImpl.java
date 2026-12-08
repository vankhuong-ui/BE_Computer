package com.example.MyProject.PRODUCT.service.impl;

import com.example.MyProject.PRODUCT.dto.categories.CategoriesRequest;
import com.example.MyProject.PRODUCT.dto.categories.CategoriesResponse;
import com.example.MyProject.PRODUCT.entity.Categories;
import com.example.MyProject.PRODUCT.mapper.CategoriesMapper;
import com.example.MyProject.PRODUCT.repository.CategoriesRepository;
import com.example.MyProject.PRODUCT.service.CatalogReadCache;
import com.example.MyProject.PRODUCT.service.CategoriesService;
import com.example.MyProject.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CategoriesServiceImpl implements CategoriesService {

    private final CategoriesRepository categoriesRepository;
    private final CategoriesMapper categoriesMapper;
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
    public void deleteCategories(Long id) {
        categoriesRepository.deleteById(id);
        evictCache();
    }

    private void evictCache() {
        if (catalogReadCache != null) {
            catalogReadCache.evictAll();
        }
    }
}
