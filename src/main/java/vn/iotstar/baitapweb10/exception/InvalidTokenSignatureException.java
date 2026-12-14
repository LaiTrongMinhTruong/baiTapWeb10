package vn.iotstar.baitapweb10.exception;

public class InvalidTokenSignatureException extends RuntimeException {
    public InvalidTokenSignatureException(String message) {
        super(message);
    }

    public InvalidTokenSignatureException(String message, Throwable cause) {
        super(message, cause);
    }
}
