package se.petly.petlyid.web;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class RegisterForm {

    @NotBlank(message = "Please enter your email")
    @Email(message = "Not a valid email address")
    @Size(max = 255)
    private String email;

    @NotBlank(message = "Please choose a password")
    @Size(min = 10, max = 100, message = "Password must be at least 10 characters")
    private String password;

    private String confirmPassword;

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public String getConfirmPassword() { return confirmPassword; }
    public void setConfirmPassword(String confirmPassword) { this.confirmPassword = confirmPassword; }
}
