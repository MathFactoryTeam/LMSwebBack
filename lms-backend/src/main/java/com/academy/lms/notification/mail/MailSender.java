package com.academy.lms.notification.mail;

public interface MailSender {

    void send(String to, String subject, String textBody);
}
