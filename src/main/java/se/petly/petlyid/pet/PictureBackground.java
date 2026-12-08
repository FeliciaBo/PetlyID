package se.petly.petlyid.pet;

/**
 * The set backgrounds an owner can choose for the square behind the pet's photo or cartoon.
 * Stored by name (EnumType.STRING); the colours live in style.css as .bg-pink, .bg-rose, ...
 */
public enum PictureBackground {
    PINK,
    ROSE,
    PLUM,
    GREY;

    /** Key of the name shown under the swatch (messages.properties: background.PINK=Ljusrosa). */
    public String getMessageKey() {
        return "background." + name();
    }

    /** The CSS class that paints this background. */
    public String getCssClass() {
        return "bg-" + name().toLowerCase(java.util.Locale.ROOT);
    }
}
