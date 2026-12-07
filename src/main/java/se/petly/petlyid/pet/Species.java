package se.petly.petlyid.pet;

/**
 * The kinds of pet an owner can choose. Stored by name (DOG, CAT, ...) in pet.species.
 * Each one has a cartoon character on the tag page; OTHER shows the Petly ID mascot.
 */
public enum Species {
    DOG("Dog"),
    CAT("Cat"),
    RABBIT("Rabbit"),
    HORSE("Horse"),
    OTHER("Other");

    private final String label;

    Species(String label) {
        this.label = label;
    }

    /** Shown in the dropdown and on the tag page. */
    public String getLabel() {
        return label;
    }

    /** File name (without .svg) of the character picture in static/images/pets. */
    public String getCharacter() {
        return this == OTHER ? "mascot" : name().toLowerCase(java.util.Locale.ROOT);
    }
}
