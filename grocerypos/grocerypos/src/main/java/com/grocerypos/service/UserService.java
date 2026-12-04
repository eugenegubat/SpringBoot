package com.grocerypos.service;

import com.grocerypos.model.User;
import com.grocerypos.repository.UserRepository;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private static final String ADMIN = "ADMIN";
    private static final String CASHIER = "CASHIER";
    private static final Set<String> ALLOWED_ROLES = Set.of(ADMIN, CASHIER);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public Optional<User> authenticate(String username, String password) {
        if (username == null || password == null) {
            return Optional.empty();
        }

        Optional<User> userResult = userRepository.findByUsername(username);
        if (userResult.isEmpty()) {
            return Optional.empty();
        }

        User user = userResult.get();
        String storedPassword = user.getPassword();
        if (isBcryptHash(storedPassword)) {
            return passwordEncoder.matches(password, storedPassword)
                    ? Optional.of(user)
                    : Optional.empty();
        }

        if (!password.equals(storedPassword)) {
            return Optional.empty();
        }

        // Upgrade a valid legacy password to BCrypt after its owner signs in.
        user.setPassword(passwordEncoder.encode(password));
        userRepository.save(user);
        return Optional.of(user);
    }

    @Transactional
    public void ensureDefaultUsers() {
        User admin = userRepository.findByUsername("admin").orElseGet(() ->
                new User("admin", passwordEncoder.encode("admin123"), "Store Administrator", ADMIN));
        admin.setRole(ADMIN);
        if (admin.getFullName() == null
                || admin.getFullName().isBlank()
                || "Store Cashier".equalsIgnoreCase(admin.getFullName().trim())) {
            admin.setFullName("Store Administrator");
        }
        userRepository.save(admin);

        if (userRepository.findByUsername("cashier").isEmpty()) {
            userRepository.save(new User(
                    "cashier",
                    passwordEncoder.encode("cashier123"),
                    "Cashier Staff",
                    CASHIER));
        }
    }

    @Transactional(readOnly = true)
    public List<User> getAllUsers() {
        return userRepository.findAllByOrderByIdAsc();
    }

    @Transactional
    public User createUser(String fullName, String username, String password, String role) {
        String cleanedFullName = fullName == null ? "" : fullName.trim();
        String cleanedUsername = username == null ? "" : username.trim();
        String cleanedPassword = password == null ? "" : password;
        String cleanedRole = role == null ? "" : role.trim().toUpperCase(Locale.ROOT);

        if (cleanedFullName.isEmpty() || cleanedUsername.isEmpty() || cleanedPassword.isEmpty()) {
            throw new IllegalArgumentException("Full name, username, and password are required.");
        }
        if (!ALLOWED_ROLES.contains(cleanedRole)) {
            throw new IllegalArgumentException("Role must be ADMIN or CASHIER.");
        }
        if (userRepository.findByUsername(cleanedUsername).isPresent()) {
            throw new IllegalArgumentException("That username is already in use.");
        }

        return userRepository.save(new User(
                cleanedUsername,
                passwordEncoder.encode(cleanedPassword),
                cleanedFullName,
                cleanedRole));
    }

    @Transactional
    public void deleteUser(Long userId, Long currentUserId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("That user no longer exists."));
        if (user.getId().equals(currentUserId)) {
            throw new IllegalArgumentException("You cannot delete the account you are currently using.");
        }
        // Keep at least one administrator so admin-only actions remain available.
        if (ADMIN.equalsIgnoreCase(user.getRole())
                && userRepository.countByRoleIgnoreCase(ADMIN) <= 1) {
            throw new IllegalArgumentException("The last remaining admin account cannot be deleted.");
        }
        userRepository.delete(user);
    }

    private boolean isBcryptHash(String value) {
        return value != null
                && (value.startsWith("$2a$") || value.startsWith("$2b$") || value.startsWith("$2y$"));
    }
}
