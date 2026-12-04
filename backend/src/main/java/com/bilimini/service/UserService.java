package com.bilimini.service;

import com.bilimini.dto.ChangePasswordRequest;
import com.bilimini.dto.UpdateProfileRequest;
import com.bilimini.entity.User;
import com.bilimini.repository.UserRepository;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class UserService {
    private final UserRepository userRepository;
    private final BCryptPasswordEncoder passwordEncoder;
    private final StorageService storageService;

    public UserService(UserRepository userRepository,
                       BCryptPasswordEncoder passwordEncoder,
                       StorageService storageService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.storageService = storageService;
    }

    @Transactional
    public User updateProfile(User user, UpdateProfileRequest request) {
        user.setNickname(request.nickname().trim());
        user.setIntroduction(request.introduction() == null ? null : request.introduction().trim());
        return userRepository.save(user);
    }

    @Transactional
    public User updateAvatar(User user, MultipartFile avatar) {
        String url = storageService.storeAvatar(avatar);
        String previous = user.getAvatar();
        user.setAvatar(url);
        User saved = userRepository.save(user);
        storageService.deleteByUrl(previous);
        return saved;
    }

    @Transactional
    public void changePassword(User user, ChangePasswordRequest request) {
        if (!passwordEncoder.matches(request.oldPassword(), user.getPassword())) {
            throw new IllegalArgumentException("原密码不正确");
        }
        if (request.oldPassword().equals(request.newPassword())) {
            throw new IllegalArgumentException("新密码不能与原密码相同");
        }
        user.setPassword(passwordEncoder.encode(request.newPassword()));
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.save(user);
    }
}
