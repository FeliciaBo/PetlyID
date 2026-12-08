package se.petly.petlyid.web;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final MustChangePasswordInterceptor mustChangePassword;

    public WebConfig(MustChangePasswordInterceptor mustChangePassword) {
        this.mustChangePassword = mustChangePassword;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // Every logged-in page except the one where the new password is chosen
        registry.addInterceptor(mustChangePassword)
                .addPathPatterns("/my/**", "/pets/**", "/admin/**")
                .excludePathPatterns("/my/profile", "/my/password");
    }
}
