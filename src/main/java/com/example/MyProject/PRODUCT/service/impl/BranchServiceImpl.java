package com.example.MyProject.PRODUCT.service.impl;

import com.example.MyProject.PRODUCT.dto.branch.BranchRequest;
import com.example.MyProject.PRODUCT.dto.branch.BranchResponse;
import com.example.MyProject.PRODUCT.entity.Branch;
import com.example.MyProject.PRODUCT.repository.BranchRepository;
import com.example.MyProject.PRODUCT.service.BranchService;
import com.example.MyProject.common.StoreConstants;
import com.example.MyProject.common.exception.BusinessException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
public class BranchServiceImpl implements BranchService {

    private final BranchRepository branchRepository;
    private final boolean multiBranchEnabled;
    private final String primaryBranchCode;

    @Autowired
    public BranchServiceImpl(
            BranchRepository branchRepository,
            @Value("${app.branch.multi-enabled:false}") boolean multiBranchEnabled,
            @Value("${app.branch.primary-code:HN-THAIHA}") String primaryBranchCode
    ) {
        this.branchRepository = branchRepository;
        this.multiBranchEnabled = multiBranchEnabled;
        this.primaryBranchCode = (primaryBranchCode != null && !primaryBranchCode.isBlank())
                ? primaryBranchCode.trim().toUpperCase(Locale.ROOT)
                : StoreConstants.PRIMARY_BRANCH_CODE;
    }

    @Override
    public boolean isMultiBranchEnabled() {
        return multiBranchEnabled;
    }

    @Override
    @Transactional
    public Branch getPrimaryBranch() {
        return branchRepository.findByCodeIgnoreCase(primaryBranchCode)
                .map(existing -> {
                    if (!existing.isActive()) {
                        existing.setActive(true);
                        return branchRepository.save(existing);
                    }
                    return existing;
                })
                .orElseGet(() -> branchRepository.save(Branch.builder()
                        .code(primaryBranchCode)
                        .name(StoreConstants.STORE_NAME)
                        .city(StoreConstants.PRIMARY_BRANCH_CITY)
                        .district(StoreConstants.PRIMARY_BRANCH_DISTRICT)
                        .address(StoreConstants.STORE_ADDRESS)
                        .phone(StoreConstants.STORE_HOTLINE)
                        .openingHours("08:00 - 21:00")
                        .services("Bán hàng · Sửa Laptop trong ngày · Trung tâm Bảo hành")
                        .active(true)
                        .build()));
    }

    @Override
    @Transactional
    public List<BranchResponse> listPublicBranches(String city) {
        if (!multiBranchEnabled) {
            return List.of(toResponse(getPrimaryBranch()));
        }
        List<Branch> list = (city != null && !city.isBlank() && !"ALL".equalsIgnoreCase(city.trim()))
                ? branchRepository.findByActiveTrueAndCityIgnoreCaseOrderByIdAsc(city.trim())
                : branchRepository.findByActiveTrueOrderByIdAsc();
        if (list.isEmpty()) {
            return List.of(toResponse(getPrimaryBranch()));
        }
        return list.stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<BranchResponse> listAllAdminBranches() {
        return branchRepository.findAllByOrderByIdAsc().stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional
    public BranchResponse createBranch(BranchRequest req) {
        if (!multiBranchEnabled) {
            throw new BusinessException("Hệ thống đang cố định 1 chi nhánh chính (" + primaryBranchCode
                    + "). Bật cấu hình MULTI_BRANCH_ENABLED=true khi cần mở rộng đa chi nhánh.");
        }
        if (req == null || req.code() == null || req.code().isBlank()
                || req.name() == null || req.name().isBlank()
                || req.city() == null || req.city().isBlank()
                || req.address() == null || req.address().isBlank()) {
            throw new BusinessException("Vui lòng nhập đầy đủ mã, tên, tỉnh/thành và địa chỉ cơ sở");
        }
        String normalizedCode = req.code().trim().toUpperCase(Locale.ROOT);
        if (branchRepository.existsByCodeIgnoreCase(normalizedCode)) {
            throw new BusinessException("Mã cơ sở đã tồn tại: " + normalizedCode);
        }

        Branch branch = Branch.builder()
                .code(normalizedCode)
                .name(req.name().trim())
                .city(req.city().trim())
                .district(req.district() != null ? req.district().trim() : null)
                .address(req.address().trim())
                .phone(req.phone() != null ? req.phone().trim() : null)
                .openingHours(req.openingHours() != null && !req.openingHours().isBlank()
                        ? req.openingHours().trim()
                        : "08:00 - 21:00")
                .services(req.services() != null ? req.services().trim() : null)
                .active(req.active() == null || req.active())
                .build();
        return toResponse(branchRepository.save(branch));
    }

    @Override
    @Transactional
    public BranchResponse updateBranch(Long id, BranchRequest req) {
        if (req == null) {
            throw new BusinessException("Dữ liệu cập nhật chi nhánh không hợp lệ");
        }
        Branch branch = branchRepository.findById(id)
                .orElseThrow(() -> new BusinessException("Không tìm thấy chi nhánh #" + id));

        boolean isPrimary = primaryBranchCode.equalsIgnoreCase(branch.getCode());

        if (isPrimary) {
            if (req.code() != null && !req.code().isBlank() && !primaryBranchCode.equalsIgnoreCase(req.code().trim())) {
                throw new BusinessException("Không thể thay đổi mã định danh của chi nhánh trụ sở chính (" + primaryBranchCode + ")");
            }
            if (Boolean.FALSE.equals(req.active())) {
                throw new BusinessException("Không thể vô hiệu hóa chi nhánh trụ sở chính (" + primaryBranchCode + ")");
            }
        } else {
            if (!multiBranchEnabled && Boolean.TRUE.equals(req.active())) {
                throw new BusinessException("Hệ thống đang cố định 1 chi nhánh chính. Bật MULTI_BRANCH_ENABLED=true để kích hoạt thêm chi nhánh.");
            }
            if (Boolean.FALSE.equals(req.active()) && branch.isActive() && branchRepository.countByActiveTrue() <= 1) {
                throw new BusinessException("Phải giữ ít nhất 1 chi nhánh đang hoạt động trên hệ thống");
            }
            if (req.code() != null && !req.code().isBlank()) {
                String newCode = req.code().trim().toUpperCase(Locale.ROOT);
                if (!newCode.equalsIgnoreCase(branch.getCode()) && branchRepository.existsByCodeIgnoreCase(newCode)) {
                    throw new BusinessException("Mã cơ sở đã tồn tại: " + newCode);
                }
                branch.setCode(newCode);
            }
            if (req.active() != null) {
                branch.setActive(req.active());
            }
        }

        if (req.name() != null && !req.name().isBlank()) branch.setName(req.name().trim());
        if (req.city() != null && !req.city().isBlank()) branch.setCity(req.city().trim());
        if (req.district() != null) branch.setDistrict(req.district().trim());
        if (req.address() != null && !req.address().isBlank()) branch.setAddress(req.address().trim());
        if (req.phone() != null) branch.setPhone(req.phone().trim());
        if (req.openingHours() != null && !req.openingHours().isBlank()) branch.setOpeningHours(req.openingHours().trim());
        if (req.services() != null) branch.setServices(req.services().trim());

        return toResponse(branchRepository.save(branch));
    }

    @Override
    @Transactional
    public void deleteBranch(Long id) {
        throw new BusinessException("Hệ thống chặn xóa vĩnh viễn chi nhánh để bảo toàn khóa ngoại đơn hàng và tồn kho lịch sử.");
    }

    private BranchResponse toResponse(Branch b) {
        return new BranchResponse(
                b.getId(),
                b.getCode(),
                b.getName(),
                b.getCity(),
                b.getDistrict(),
                b.getAddress(),
                b.getPhone(),
                b.getOpeningHours(),
                b.getServices(),
                b.isActive()
        );
    }
}
