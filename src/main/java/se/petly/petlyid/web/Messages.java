package se.petly.petlyid.web;

import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

/**
 * Looks up a text in messages.properties (Swedish) or messages_en.properties (English),
 * in the language of the current request. Used for texts made in Java, such as the
 * "Saved ✓" message shown after a redirect. Templates use #{key} instead.
 */
@Component
public class Messages {

    private final MessageSource source;

    public Messages(MessageSource source) {
        this.source = source;
    }

    /** {@code get("flash.tagRetired", code)} fills {0} in the text with the code. */
    public String get(String key, Object... args) {
        return source.getMessage(key, args, LocaleContextHolder.getLocale());
    }
}
