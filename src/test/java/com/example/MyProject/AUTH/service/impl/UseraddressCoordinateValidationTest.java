package com.example.MyProject.AUTH.service.impl;

import com.example.MyProject.AUTH.dto.address.request.UseraddressRequest;
import com.example.MyProject.AUTH.mapper.UseraddressMapper;
import com.example.MyProject.AUTH.repository.UseraddressRepository;
import com.example.MyProject.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

class UseraddressCoordinateValidationTest {

    private final UseraddressServiceImpl service = new UseraddressServiceImpl(
            mock(UseraddressMapper.class),
            mock(UseraddressRepository.class)
    );

    @Test
    void rejectsIncompleteOrOutOfRangeCoordinates() {
        assertThrows(BusinessException.class, () -> service.createUseraddress(request(21.0, null)));
        assertThrows(BusinessException.class, () -> service.createUseraddress(request(91.0, 105.0)));
        assertThrows(BusinessException.class, () -> service.createUseraddress(request(21.0, 181.0)));
    }

    private UseraddressRequest request(Double latitude, Double longitude) {
        return new UseraddressRequest("Nguyễn Văn A", "0912345678", "123 Thái Hà", "false", latitude, longitude);
    }
}
