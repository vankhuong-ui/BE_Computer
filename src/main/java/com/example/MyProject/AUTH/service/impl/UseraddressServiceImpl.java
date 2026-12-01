package com.example.MyProject.AUTH.service.impl;

import com.example.MyProject.AUTH.dto.address.request.UseraddressRequest;
import com.example.MyProject.AUTH.dto.address.response.UseraddressResponse;
import com.example.MyProject.AUTH.entity.Account;
import com.example.MyProject.AUTH.entity.Useraddresses;
import com.example.MyProject.AUTH.mapper.UseraddressMapper;
import com.example.MyProject.AUTH.repository.UseraddressRepository;
import com.example.MyProject.AUTH.service.UseraddressService;
import com.example.MyProject.common.PhoneValidator;
import com.example.MyProject.common.SecurityUtils;
import com.example.MyProject.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class UseraddressServiceImpl implements UseraddressService {

    private final UseraddressMapper useraddressMapper;
    private final UseraddressRepository useraddressRepository;

    @Override
    @Transactional
    public void createUseraddress(UseraddressRequest useraddressRequest) {
        validateCoordinates(useraddressRequest.latitude(), useraddressRequest.longitude());
        Account account = getCurrentAccount();
        List<Useraddresses> useraddressList = useraddressRepository.findByAccountId(account.getId());
        String normalizedPhone = PhoneValidator.validateAndNormalize(useraddressRequest.phone());
        String cleanName = useraddressRequest.username() != null ? useraddressRequest.username().trim() : "";
        String cleanAddr = useraddressRequest.address() != null ? useraddressRequest.address().trim() : "";
        if (cleanName.isEmpty() || cleanAddr.isEmpty()) {
            throw new BusinessException("Vui lòng nhập đầy đủ họ tên và địa chỉ nhận hàng");
        }

        for (Useraddresses existing : useraddressList) {
            if (cleanAddr.equalsIgnoreCase(existing.getAddress() != null ? existing.getAddress().trim() : "")
                    && normalizedPhone.equals(existing.getPhone())
                    && cleanName.equalsIgnoreCase(existing.getUsername() != null ? existing.getUsername().trim() : "")) {
                if (Boolean.TRUE.equals(useraddressRequest.defaultaddress()) && !Boolean.TRUE.equals(existing.getDefaultaddress())) {
                    clearDefaultAddresses(useraddressList);
                    existing.setDefaultaddress(true);
                }
                if (useraddressRequest.latitude() != null) existing.setLatitude(useraddressRequest.latitude());
                if (useraddressRequest.longitude() != null) existing.setLongitude(useraddressRequest.longitude());
                useraddressRepository.save(existing);
                return;
            }
        }

        if (useraddressList.size() >= 5) {
            throw new BusinessException("Mỗi tài khoản chỉ được đăng ký tối đa 5 địa chỉ nhận hàng");
        }

        boolean shouldBeDefault = Boolean.TRUE.equals(useraddressRequest.defaultaddress()) || useraddressList.isEmpty();
        if (shouldBeDefault) {
            clearDefaultAddresses(useraddressList);
        }

        Useraddresses useraddresses = useraddressMapper.toEntity(useraddressRequest);
        useraddresses.setUsername(cleanName);
        useraddresses.setAddress(cleanAddr);
        useraddresses.setPhone(normalizedPhone);
        useraddresses.setDefaultaddress(shouldBeDefault);
        useraddresses.setAccount(account);
        useraddressRepository.save(useraddresses);
    }

    @Override
    @Transactional
    public void updateUseraddress(Long id, UseraddressRequest useraddressRequest) {
        validateCoordinates(useraddressRequest.latitude(), useraddressRequest.longitude());
        Account account = getCurrentAccount();
        Useraddresses useraddresses = requireOwnedAddress(id, account.getId());
        String normalizedPhone = null;
        if (useraddressRequest.phone() != null) {
            normalizedPhone = PhoneValidator.validateAndNormalize(useraddressRequest.phone());
        }
        if (Boolean.TRUE.equals(useraddressRequest.defaultaddress())) {
            List<Useraddresses> useraddressList = useraddressRepository.findByAccountId(account.getId());
            clearDefaultAddresses(useraddressList);
        }
        useraddressMapper.updateUseraddress(useraddressRequest, useraddresses);
        if (useraddressRequest.username() != null) {
            useraddresses.setUsername(useraddressRequest.username().trim());
        }
        if (useraddressRequest.address() != null) {
            useraddresses.setAddress(useraddressRequest.address().trim());
        }
        if (normalizedPhone != null) {
            useraddresses.setPhone(normalizedPhone);
        }
        useraddressRepository.save(useraddresses);
    }

    private void validateCoordinates(Double latitude, Double longitude) {
        if ((latitude == null) != (longitude == null)) {
            throw new BusinessException("Vui lòng cung cấp đủ kinh độ và vĩ độ.");
        }
        if (latitude != null && (!Double.isFinite(latitude) || latitude < -90 || latitude > 90)) {
            throw new BusinessException("Vĩ độ phải nằm trong khoảng từ -90 đến 90.");
        }
        if (longitude != null && (!Double.isFinite(longitude) || longitude < -180 || longitude > 180)) {
            throw new BusinessException("Kinh độ phải nằm trong khoảng từ -180 đến 180.");
        }
    }

    private void clearDefaultAddresses(List<Useraddresses> list) {
        for (Useraddresses item : list) {
            if (Boolean.TRUE.equals(item.getDefaultaddress())) {
                item.setDefaultaddress(false);
                useraddressRepository.save(item);
            }
        }
    }

    @Override
    @Transactional
    public void deleteUseraddress(Long id) {
        Account account = getCurrentAccount();
        Useraddresses useraddresses = requireOwnedAddress(id, account.getId());
        useraddressRepository.delete(useraddresses);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UseraddressResponse> listaddress() {
        Account account = getCurrentAccount();
        return useraddressRepository.findByAccountId(account.getId()).stream()
                .map(useraddressMapper::toRespon)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Useraddresses requireOwnedAddress(Long addressId, Long accountId) {
        return useraddressRepository.findByIdAndAccountId(addressId, accountId)
                .orElseThrow(() -> new BusinessException("Địa chỉ không tồn tại hoặc không thuộc tài khoản của bạn"));
    }

    @Override
    @Transactional
    public Useraddresses resolveAddressForOrder(
            Account account,
            Long addressId,
            boolean isStorePickup,
            String receiverName,
            String receiverPhone,
            String pickupAddressSummary
    ) {
        Long accountId = account.getId();
        if (addressId != null) {
            return requireOwnedAddress(addressId, accountId);
        }
        if (isStorePickup) {
            List<Useraddresses> userAddrs = useraddressRepository.findByAccountId(accountId);
            if (!userAddrs.isEmpty()) {
                return userAddrs.stream()
                        .filter(a -> Boolean.TRUE.equals(a.getDefaultaddress()))
                        .findFirst()
                        .orElse(userAddrs.get(0));
            }
            Useraddresses autoAddr = new Useraddresses();
            autoAddr.setAccount(account);
            autoAddr.setUsername(receiverName != null && !receiverName.isBlank()
                    ? receiverName.trim()
                    : (account.getAccountname() != null ? account.getAccountname() : "Khách hàng"));
            autoAddr.setPhone(receiverPhone != null && !receiverPhone.isBlank()
                    ? PhoneValidator.validateAndNormalize(receiverPhone)
                    : "0900000000");
            autoAddr.setAddress(pickupAddressSummary);
            autoAddr.setDefaultaddress(true);
            return useraddressRepository.save(autoAddr);
        }
        throw new BusinessException("Vui lòng chọn địa chỉ giao hàng");
    }

    private Account getCurrentAccount() {
        return SecurityUtils.requireCurrentAccount();
    }
}
