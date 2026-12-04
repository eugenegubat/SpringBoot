package com.grocerypos.controller;

import com.grocerypos.dto.CurrentUserView;
import com.grocerypos.security.SessionAuthorization;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice
public class NavigationModelAdvice {

    private final SessionAuthorization authorization;

    public NavigationModelAdvice(SessionAuthorization authorization) {
        this.authorization = authorization;
    }

    @ModelAttribute("currentUser")
    public CurrentUserView currentUser(HttpSession session) {
        return authorization.currentUser(session)
                .map(user -> new CurrentUserView(
                        user.getId(), user.getUsername(), user.getFullName(), user.getRole()))
                .orElse(null);
    }
}
