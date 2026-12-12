package com.example.MyProject.REVIEW.controller;

import com.example.MyProject.AUTH.service.RedisRateLimiterService;
import com.example.MyProject.common.ApiResponse;
import com.example.MyProject.common.BaseController;
import com.example.MyProject.common.exception.BusinessException;
import com.example.MyProject.REVIEW.dto.repair.RepairBookingRequest;
import com.example.MyProject.REVIEW.dto.repair.RepairBookingResponse;
import com.example.MyProject.REVIEW.service.RepairBookingService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/repairs")
public class RepairBookingController extends BaseController {

    private static final int REPAIR_IP_RATE_LIMIT = 5;
    private static final Duration REPAIR_IP_RATE_WINDOW = Duration.ofMinutes(10);

    private final RepairBookingService repairBookingService;

    @Autowired(required = false)
    private RedisRateLimiterService rateLimiterService;

    // 1. Đặt lịch sửa chữa (Cho phép cả khách vãng lai lẫn tài khoản đã đăng nhập, có chống spam theo IP)
    @PostMapping
    public ApiResponse<RepairBookingResponse> createBooking(
            @RequestBody RepairBookingRequest request,
            HttpServletRequest httpRequest
    ) {
        if (rateLimiterService != null && httpRequest != null) {
            String ip = httpRequest.getRemoteAddr();
            if (ip != null && !ip.isBlank()) {
                boolean allowed = rateLimiterService.allowRequest(
                        "repair:ip:" + ip.trim(),
                        REPAIR_IP_RATE_LIMIT,
                        REPAIR_IP_RATE_WINDOW
                );
                if (!allowed) {
                    throw new BusinessException("Bạn đã gửi quá nhiều yêu cầu đặt lịch. Vui lòng thử lại sau ít phút.");
                }
            }
        }
        return successDataResponse("Đặt lịch sửa chữa thành công!", repairBookingService.createBooking(request));
    }

    // 2. Khách hàng xem lịch hẹn sửa chữa của mình
    @GetMapping("/my-bookings")
    @PreAuthorize("hasAnyAuthority('USER', 'ADMIN', 'ROLE_USER', 'ROLE_ADMIN')")
    public ApiResponse<Page<RepairBookingResponse>> getMyBookings(
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "10") int size
    ) {
        PageRequest pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());
        return successDataResponse("Lấy lịch hẹn sửa chữa thành công!", repairBookingService.getMyBookings(pageable));
    }

    // 3. Admin xem toàn bộ lịch hẹn sửa chữa
    @GetMapping("/admin/all")
    @PreAuthorize("hasAnyAuthority('ADMIN', 'ROLE_ADMIN')")
    public ApiResponse<Page<RepairBookingResponse>> getAllBookings(
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "10") int size,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "serviceMethod", required = false) String serviceMethod,
            @RequestParam(name = "keyword", required = false) String keyword
    ) {
        PageRequest pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());
        return successDataResponse(
                "Lấy danh sách lịch hẹn thành công!",
                repairBookingService.getAllBookings(pageable, status, serviceMethod, keyword)
        );
    }

    // 4. Admin cập nhật trạng thái lịch hẹn & ghi chú kỹ thuật viên
    @PatchMapping("/admin/{id}/status")
    @PreAuthorize("hasAnyAuthority('ADMIN', 'ROLE_ADMIN')")
    public ApiResponse<RepairBookingResponse> updateStatus(
            @PathVariable("id") Long id,
            @RequestParam("status") String status,
            @RequestParam(value = "adminNote", required = false) String adminNote,
            @RequestBody(required = false) Map<String, String> body
    ) {
        String note = adminNote;
        if ((note == null || note.isBlank()) && body != null && body.containsKey("adminNote")) {
            note = body.get("adminNote");
        }
        return successDataResponse(
                "Cập nhật trạng thái lịch hẹn thành công!",
                repairBookingService.updateBookingStatus(id, status, note)
        );
    }
}
