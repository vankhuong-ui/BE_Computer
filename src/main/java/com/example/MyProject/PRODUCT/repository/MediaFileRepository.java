package com.example.MyProject.PRODUCT.repository;

import com.example.MyProject.PRODUCT.entity.MediaFile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface MediaFileRepository extends JpaRepository<MediaFile, String> {
}
