package com.bilimini.config;

import com.bilimini.entity.User;
import com.bilimini.entity.VideoCategory;
import com.bilimini.entity.VideoTag;
import com.bilimini.repository.UserRepository;
import com.bilimini.repository.VideoCategoryRepository;
import com.bilimini.repository.VideoTagRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class DataInitializer implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final VideoCategoryRepository categoryRepository;
    private final UserRepository userRepository;
    private final VideoTagRepository tagRepository;
    private final BCryptPasswordEncoder passwordEncoder;

    @Value("${app.seed-admin:true}")
    private boolean seedAdmin;

    @Value("${app.admin-username:admin}")
    private String adminUsername;

    @Value("${app.admin-password:admin123}")
    private String adminPassword;

    public DataInitializer(VideoCategoryRepository categoryRepository,
                           UserRepository userRepository,
                           VideoTagRepository tagRepository,
                           BCryptPasswordEncoder passwordEncoder) {
        this.categoryRepository = categoryRepository;
        this.userRepository = userRepository;
        this.tagRepository = tagRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        seedCategories();
        seedTags();
        seedAdmin();
    }

    private void seedCategories() {
        if (categoryRepository.count() > 0) {
            return;
        }
        List<String> names = List.of("动画", "游戏", "音乐", "知识", "科技", "生活", "影视");
        for (int i = 0; i < names.size(); i++) {
            VideoCategory category = new VideoCategory();
            category.setName(names.get(i));
            category.setSortOrder(i + 1);
            category.setStatus(1);
            categoryRepository.save(category);
        }
    }

    private void seedTags() {
        if (tagRepository.count() > 0) {
            return;
        }
        List<String> names = List.of("教程", "搞笑", "原创", "翻唱", "实况", "攻略",
                "评测", "日常", "Vlog", "知识分享", "动漫", "短片");
        for (String name : names) {
            VideoTag tag = new VideoTag();
            tag.setName(name);
            tag.setStatus(1);
            tagRepository.save(tag);
        }
    }

    private void seedAdmin() {
        if (!seedAdmin || userRepository.existsByUsername(adminUsername)) {
            return;
        }
        User admin = new User();
        admin.setUsername(adminUsername);
        admin.setPassword(passwordEncoder.encode(adminPassword));
        admin.setNickname("管理员");
        admin.setRole("ADMIN");
        admin.setStatus(1);
        userRepository.save(admin);
        if ("admin123".equals(adminPassword)) {
            log.warn("已创建默认管理员账号 [{}]，当前使用默认密码，请登录后立即修改，或通过 ADMIN_PASSWORD 环境变量指定初始密码",
                    adminUsername);
        } else {
            log.info("已创建管理员账号 [{}]", adminUsername);
        }
    }
}
