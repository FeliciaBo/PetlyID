package se.petly.petlyid.pet;

/** The uploaded file can't be used as a photo. The message is shown to the owner as it is. */
public class InvalidPhotoException extends RuntimeException {
    public InvalidPhotoException(String message) {
        super(message);
    }
}
