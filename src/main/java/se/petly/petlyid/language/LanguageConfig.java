package se.petly.petlyid.language;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.i18n.LocaleChangeInterceptor;
import se.petly.petlyid.user.AppUserRepository;

/**
 * Swedish is the main language, English the option.
 *   - Texts live in messages.properties (Swedish) and messages_en.properties (English).
 *   - Adding ?lang=en or ?lang=sv to any address switches language (the SV | EN links in the menu).
 *   - The choice is kept in a cookie, and for logged-in users also on their account (UserLocaleResolver).
 */
@Configuration
public class LanguageConfig implements WebMvcConfigurer {

    /** Spring looks for a bean with exactly this name to find each request's language. */
    @Bean
    public UserLocaleResolver localeResolver(AppUserRepository users) {
        return new UserLocaleResolver(users);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        LocaleChangeInterceptor interceptor = new LocaleChangeInterceptor();
        interceptor.setParamName("lang");
        interceptor.setIgnoreInvalidLocale(true); // ?lang=nonsense is ignored, not an error page
        registry.addInterceptor(interceptor);
    }
}
