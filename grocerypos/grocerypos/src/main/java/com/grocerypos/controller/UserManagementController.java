package com.grocerypos.controller;

import com.grocerypos.dto.UserForm;
import com.grocerypos.model.User;
import com.grocerypos.security.SessionAuthorization;
import com.grocerypos.service.UserService;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/users")
public class UserManagementController {

    private final UserService userService;
    private final SessionAuthorization authorization;

    public UserManagementController(UserService userService, SessionAuthorization authorization) {
        this.userService = userService;
        this.authorization = authorization;
    }

    @GetMapping
    public String listUsers(Model model, HttpSession session) {
        authorization.requireAdmin(session);
        return renderUsers(model, new UserForm());
    }

    @PostMapping
    public String createUser(
            @Valid @ModelAttribute("userForm") UserForm form,
            BindingResult result,
            Model model,
            HttpSession session,
            RedirectAttributes redirectAttributes) {
        authorization.requireAdmin(session);
        if (result.hasErrors()) {
            model.addAttribute("errorMessage", "Please correct the highlighted fields and try again.");
            form.setPassword("");
            return renderUsers(model, form);
        }

        try {
            userService.createUser(form.getFullName(), form.getUsername(), form.getPassword(), form.getRole());
        } catch (IllegalArgumentException | DataIntegrityViolationException exception) {
            model.addAttribute("errorMessage",
                    exception instanceof IllegalArgumentException
                            ? exception.getMessage()
                            : "That username is already in use.");
            form.setPassword("");
            return renderUsers(model, form);
        }

        redirectAttributes.addFlashAttribute("successMessage", "User created successfully.");
        return "redirect:/users";
    }

    @PostMapping("/{id}/delete")
    public String deleteUser(
            @PathVariable Long id,
            HttpSession session,
            RedirectAttributes redirectAttributes) {
        User currentUser = authorization.requireAdmin(session);
        try {
            userService.deleteUser(id, currentUser.getId());
            redirectAttributes.addFlashAttribute("successMessage", "User deleted successfully.");
        } catch (IllegalArgumentException exception) {
            redirectAttributes.addFlashAttribute("errorMessage", exception.getMessage());
        }
        return "redirect:/users";
    }

    private String renderUsers(Model model, UserForm form) {
        model.addAttribute("users", userService.getAllUsers());
        model.addAttribute("userForm", form);
        return "users";
    }
}
