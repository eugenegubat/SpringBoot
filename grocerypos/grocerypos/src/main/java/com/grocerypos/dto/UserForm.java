package com.grocerypos.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class UserForm {

    @NotBlank(message = "Full name is required.")
    @Size(max = 255, message = "Full name must be 255 characters or fewer.")
    private String fullName;

    @NotBlank(message = "Username is required.")
    @Size(max = 255, message = "Username must be 255 characters or fewer.")
    private String username;

    @NotBlank(message = "Password is required.")
    private String password;

    @NotBlank(message = "Choose a role.")
    @Pattern(regexp = "(?i)ADMIN|CASHIER", message = "Role must be ADMIN or CASHIER.")
    private String role = "CASHIER";

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
}
