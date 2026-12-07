package se.petly.petlyid.pet;

/**
 * The set backgrounds an owner can choose for the square behind the pet's photo or cartoon.
 * Stored by name (EnumType.STRING); the colours live in style.css as .bg-pink, .bg-rose, ...
 */
public enum PictureBackground {
    PINK("Soft pink"),
    ROSE("Rose"),
    PLUM("Plum"),
    GREY("Light grey");

    private final String label;

    PictureBackground(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** The CSS class that paints this background. */
    public String getCssClass() {
        return "bg-" + name().toLowerCase(java.util.Locale.ROOT);
    }
}
