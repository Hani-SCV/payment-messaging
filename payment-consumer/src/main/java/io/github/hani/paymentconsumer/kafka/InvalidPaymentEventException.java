package io.github.hani.paymentconsumer.kafka;

public class InvalidPaymentEventException extends RuntimeException {

    public InvalidPaymentEventException(String message) {
        super(message);
    }
}
