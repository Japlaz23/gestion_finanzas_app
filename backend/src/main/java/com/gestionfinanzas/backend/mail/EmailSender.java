package com.gestionfinanzas.backend.mail;

/** Envía correos transaccionales. */
public interface EmailSender {

    /**
     * Envía un correo. Lanza {@link EmailDeliveryException} si el proveedor lo rechaza.
     *
     * @return false si el envío de correo no está configurado y no se ha enviado nada
     */
    boolean send(String toEmail, String toName, String subject, String textContent, String htmlContent);
}
