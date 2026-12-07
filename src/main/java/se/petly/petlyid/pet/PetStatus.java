package se.petly.petlyid.pet;

/** A tag is never deleted: when it shouldn't be used any more it becomes RETIRED. */
public enum PetStatus {
    /** Normal tag: can be activated, edited and scanned. */
    ACTIVE,
    /** Taken out of use: scanning shows "no longer in use"; it can't be activated or edited. */
    RETIRED
}
