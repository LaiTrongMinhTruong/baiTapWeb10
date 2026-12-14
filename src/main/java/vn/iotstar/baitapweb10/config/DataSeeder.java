package vn.iotstar.baitapweb10.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import vn.iotstar.baitapweb10.entity.Role;
import vn.iotstar.baitapweb10.entity.User;
import vn.iotstar.baitapweb10.repository.UserRepository;

@Slf4j
@Component
@Profile("!test")
@RequiredArgsConstructor
public class DataSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(String... args) {
        seedUser("admin@vaulta.vn", "Quản trị hệ thống", "Admin@123456", "0901000001", Role.ADMIN, true, false);
        seedUser("minh.anh@vaulta.vn", "Nguyễn Minh Anh", "User@123456", "0901000002", Role.USER, true, false);
        seedUser("hoang.nam@vaulta.vn", "Trần Hoàng Nam", "User@123456", "0901000003", Role.USER, true, false);
        seedUser("quoc.bao@vaulta.vn", "Lê Quốc Bảo", "User@123456", "0901000004", Role.USER, true, true);
    }

    private void seedUser(String email, String fullName, String rawPassword, String phone,
                          Role role, boolean emailVerified, boolean locked) {
        if (userRepository.existsByEmailIgnoreCase(email)) {
            return;
        }
        User user = User.builder()
                .email(email)
                .fullName(fullName)
                .password(passwordEncoder.encode(rawPassword))
                .phone(phone)
                .role(role)
                .emailVerified(emailVerified)
                .locked(locked)
                .build();
        userRepository.save(user);
        log.info("Seeded account: {} (role={})", email, role);
    }
}
