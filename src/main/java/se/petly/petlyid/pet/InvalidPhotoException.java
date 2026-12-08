package se.petly.petlyid.pet;

/**
 * The uploaded file can't be used as a photo. The message is a key in messages.properties
 * (e.g. "photo.notPicture"); OwnerController turns it into text in the owner's language.
 */
public class InvalidPhotoException extends RuntimeException {
    public InvalidPhotoException(String messageKey) {
        super(messageKey);
    }

    public String getMessageKey() {
        return getMessage();
    }
}
