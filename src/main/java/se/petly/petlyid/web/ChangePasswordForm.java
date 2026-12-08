package se.petly.petlyid.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The "Change password" form on /my/password. Same length rule as RegisterForm. */
public class ChangePasswordForm {

    @NotBlank(message = "{error.currentPassword.required}")
    private String currentPassword;

    @NotBlank(message = "{error.newPassword.required}")
    @Size(min = 10, max = 100, message = "{error.password.length}")
    private String newPassword;

    private String confirmPassword;

    public String getCurrentPassword() { return currentPassword; }
    public void setCurrentPassword(String currentPassword) { this.currentPassword = currentPassword; }
    public String getNewPassword() { return newPassword; }
    public void setNewPassword(String newPassword) { this.newPassword = newPassword; }
    public String getConfirmPassword() { return confirmPassword; }
    public void setConfirmPassword(String confirmPassword) { this.confirmPassword = confirmPassword; }
}
