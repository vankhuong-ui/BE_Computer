package com.example.MyProject.PRODUCT.service;

import com.example.MyProject.PRODUCT.dto.branch.BranchRequest;
import com.example.MyProject.PRODUCT.dto.branch.BranchResponse;
import com.example.MyProject.PRODUCT.entity.Branch;
import com.example.MyProject.PRODUCT.repository.BranchRepository;
import com.example.MyProject.PRODUCT.service.impl.BranchServiceImpl;
import com.example.MyProject.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BranchServiceTest {

    @Mock
    private BranchRepository branchRepository;

    @Test
    void singleStoreModePinsPublicBranchesToPrimaryShowroomOnly() {
        Branch primary = Branch.builder()
                .id(1L)
                .code("HN-THAIHA")
                .name("HK COMPUTER — Showroom Chính")
                .city("Hà Nội")
                .address("123 Thái Hà")
                .active(true)
                .build();
        when(branchRepository.findByCodeIgnoreCase("HN-THAIHA")).thenReturn(Optional.of(primary));

        BranchServiceImpl service = new BranchServiceImpl(branchRepository, false, "HN-THAIHA");
        List<BranchResponse> branches = service.listPublicBranches(null);

        assertThat(branches).hasSize(1);
        assertThat(branches.get(0).code()).isEqualTo("HN-THAIHA");
    }

    @Test
    void physicalDeletionOfBranchesIsAlwaysBlockedToPreserveHistoricalForeignKeys() {
        BranchServiceImpl service = new BranchServiceImpl(branchRepository, true, "HN-THAIHA");

        assertThatThrownBy(() -> service.deleteBranch(1L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("chặn xóa");
    }

    @Test
    void primaryBranchCannotBeDisabledOrHaveItsCodeChanged() {
        Branch primary = Branch.builder()
                .id(1L)
                .code("HN-THAIHA")
                .name("HK COMPUTER — Showroom Chính")
                .city("Hà Nội")
                .address("123 Thái Hà")
                .active(true)
                .build();
        when(branchRepository.findById(1L)).thenReturn(Optional.of(primary));

        BranchServiceImpl service = new BranchServiceImpl(branchRepository, true, "HN-THAIHA");

        BranchRequest disableReq = new BranchRequest("HN-THAIHA", null, null, null, null, null, null, null, false);
        assertThatThrownBy(() -> service.updateBranch(1L, disableReq))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("vô hiệu hóa chi nhánh trụ sở chính");

        BranchRequest renameCodeReq = new BranchRequest("OTHER-CODE", null, null, null, null, null, null, null, true);
        assertThatThrownBy(() -> service.updateBranch(1L, renameCodeReq))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("mã định danh");
    }

    @Test
    void singleStoreModeBlocksCreatingOrActivatingSecondaryBranchUntilFlagIsEnabled() {
        Branch secondary = Branch.builder()
                .id(2L)
                .code("HCM-QUAN10")
                .name("HK COMPUTER - Quận 10")
                .city("TP.HCM")
                .address("456 CMT8")
                .active(false)
                .build();
        when(branchRepository.findById(2L)).thenReturn(Optional.of(secondary));

        BranchServiceImpl pinnedService = new BranchServiceImpl(branchRepository, false, "HN-THAIHA");

        BranchRequest createReq = new BranchRequest("DN-HAICHAU", "HK Đà Nẵng", "Đà Nẵng", "Hải Châu", "142 Hàm Nghi", "0236", "08:00 - 21:00", "Bán hàng", true);
        assertThatThrownBy(() -> pinnedService.createBranch(createReq))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("cố định 1 chi nhánh");

        BranchRequest activateSecondaryReq = new BranchRequest(null, null, null, null, null, null, null, null, true);
        assertThatThrownBy(() -> pinnedService.updateBranch(2L, activateSecondaryReq))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("cố định 1 chi nhánh");

        // When multi-branch expansion flag is enabled later, creating new branch works cleanly
        BranchServiceImpl expandedService = new BranchServiceImpl(branchRepository, true, "HN-THAIHA");
        when(branchRepository.existsByCodeIgnoreCase("DN-HAICHAU")).thenReturn(false);
        when(branchRepository.save(any(Branch.class))).thenAnswer(inv -> {
            Branch saved = inv.getArgument(0);
            saved.setId(3L);
            return saved;
        });

        BranchResponse created = expandedService.createBranch(createReq);
        assertThat(created.id()).isEqualTo(3L);
        assertThat(created.code()).isEqualTo("DN-HAICHAU");
        assertThat(created.active()).isTrue();
    }
}
