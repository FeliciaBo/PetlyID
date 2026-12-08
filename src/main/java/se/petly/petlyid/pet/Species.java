package se.petly.petlyid.pet;

/**
 * The kinds of pet an owner can choose. Stored by name (DOG, CAT, ...) in pet.species.
 * Each one has a cartoon character on the tag page; OTHER shows a paw print.
 */
public enum Species {
    DOG,
    CAT,
    RABBIT,
    HORSE,
    OTHER;

    /** Key of the name shown in the dropdown and on the tag page (messages.properties: species.DOG=Hund). */
    public String getMessageKey() {
        return "species." + name();
    }

    /** File name (without .svg) of the character picture in static/images/pets. */
    public String getCharacter() {
        return this == OTHER ? "paw" : name().toLowerCase(java.util.Locale.ROOT);
    }
}
