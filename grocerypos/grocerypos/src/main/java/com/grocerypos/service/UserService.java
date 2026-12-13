package com.grocerypos.service;

import com.grocerypos.model.User;
import com.grocerypos.repository.UserRepository;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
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
    private final String bootstrapAdminUsername;
    private final String bootstrapAdminPassword;
    private final String bootstrapAdminFullName;
    private final String bootstrapCashierUsername;
    private final String bootstrapCashierPassword;
    private final String bootstrapCashierFullName;

    public UserService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.bootstrap.admin-username:}") String bootstrapAdminUsername,
            @Value("${app.bootstrap.admin-password:}") String bootstrapAdminPassword,
            @Value("${app.bootstrap.admin-full-name:Store Administrator}") String bootstrapAdminFullName,
            @Value("${app.bootstrap.cashier-username:}") String bootstrapCashierUsername,
            @Value("${app.bootstrap.cashier-password:}") String bootstrapCashierPassword,
            @Value("${app.bootstrap.cashier-full-name:Cashier Staff}") String bootstrapCashierFullName) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.bootstrapAdminUsername = bootstrapAdminUsername;
        this.bootstrapAdminPassword = bootstrapAdminPassword;
        this.bootstrapAdminFullName = bootstrapAdminFullName;
        this.bootstrapCashierUsername = bootstrapCashierUsername;
        this.bootstrapCashierPassword = bootstrapCashierPassword;
        this.bootstrapCashierFullName = bootstrapCashierFullName;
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
        String adminUsername = clean(bootstrapAdminUsername);
        String adminPassword = bootstrapAdminPassword == null ? "" : bootstrapAdminPassword;
        String cashierUsername = clean(bootstrapCashierUsername);
        String cashierPassword = bootstrapCashierPassword == null ? "" : bootstrapCashierPassword;

        validateBootstrapCredentials(adminUsername, adminPassword, "administrator");
        validateBootstrapCredentials(cashierUsername, cashierPassword, "cashier");
        if (cashierUsername != null && cashierUsername.equalsIgnoreCase(adminUsername)) {
            throw new IllegalStateException("Bootstrap administrator and cashier usernames must be different.");
        }

        if (userRepository.countByRoleIgnoreCase(ADMIN) == 0) {
            if (adminUsername == null) {
                throw new IllegalStateException(
                        "Set BOOTSTRAP_ADMIN_USERNAME and BOOTSTRAP_ADMIN_PASSWORD to create the first administrator.");
            }
            if (userRepository.findByUsername(adminUsername).isPresent()) {
                throw new IllegalStateException(
                        "The bootstrap administrator username is already assigned to a non-admin account.");
            }
            userRepository.save(new User(
                    adminUsername,
                    passwordEncoder.encode(adminPassword),
                    defaultName(bootstrapAdminFullName, "Store Administrator"),
                    ADMIN));
        }

        if (cashierUsername != null && userRepository.findByUsername(cashierUsername).isEmpty()) {
            userRepository.save(new User(
                    cashierUsername,
                    passwordEncoder.encode(cashierPassword),
                    defaultName(bootstrapCashierFullName, "Cashier Staff"),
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

    private void validateBootstrapCredentials(String username, String password, String accountType) {
        if ((username == null) != password.isBlank()) {
            throw new IllegalStateException(
                    "Configure both the bootstrap " + accountType + " username and password, or neither.");
        }
    }

    private String clean(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private String defaultName(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }
}
