package com.grocerypos.security;

import com.grocerypos.model.User;
import com.grocerypos.repository.UserRepository;
import jakarta.servlet.http.HttpSession;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class SessionAuthorization {

    private final UserRepository userRepository;

    public SessionAuthorization(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public Optional<User> currentUser(HttpSession session) {
        Object username = session.getAttribute("loggedInUser");
        if (!(username instanceof String value) || value.isBlank()) {
            return Optional.empty();
        }
        return userRepository.findByUsername(value);
    }

    public User requireAuthenticated(HttpSession session) {
        return currentUser(session).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Please log in to continue."));
    }

    public User requireAdmin(HttpSession session) {
        User user = requireAuthenticated(session);
        // Centralize the admin-only check so controllers enforce the same RBAC rule.
        if (!"ADMIN".equalsIgnoreCase(user.getRole())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator access is required.");
        }
        return user;
    }

    public boolean isAdmin(HttpSession session) {
        return currentUser(session)
                .map(user -> "ADMIN".equalsIgnoreCase(user.getRole()))
                .orElse(false);
    }
}
