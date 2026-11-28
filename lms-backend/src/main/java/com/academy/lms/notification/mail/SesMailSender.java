package com.academy.lms.notification.mail;

import com.academy.lms.global.config.AppProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sesv2.SesV2Client;
import software.amazon.awssdk.services.sesv2.model.Body;
import software.amazon.awssdk.services.sesv2.model.Content;
import software.amazon.awssdk.services.sesv2.model.Destination;
import software.amazon.awssdk.services.sesv2.model.EmailContent;
import software.amazon.awssdk.services.sesv2.model.Message;
import software.amazon.awssdk.services.sesv2.model.SendEmailRequest;

/** SES 샌드박스에서는 보내는 주소와 받는 주소(선생님) 모두 인증해야 발송된다 */
@Component
@ConditionalOnProperty(name = "app.mail.provider", havingValue = "ses")
public class SesMailSender implements MailSender {

    private final SesV2Client ses;
    private final String from;

    public SesMailSender(SesV2Client ses, AppProperties.Mail properties) {
        this.ses = ses;
        this.from = properties.from();
    }

    @Override
    public void send(String to, String subject, String textBody) {
        SendEmailRequest request = SendEmailRequest.builder()
                .fromEmailAddress(from)
                .destination(Destination.builder().toAddresses(to).build())
                .content(EmailContent.builder()
                        .simple(Message.builder()
                                .subject(utf8(subject))
                                .body(Body.builder().text(utf8(textBody)).build())
                                .build())
                        .build())
                .build();
        ses.sendEmail(request);
    }

    private static Content utf8(String data) {
        return Content.builder().data(data).charset("UTF-8").build();
    }
}
