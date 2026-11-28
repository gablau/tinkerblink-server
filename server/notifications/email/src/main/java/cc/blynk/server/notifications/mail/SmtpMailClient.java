package cc.blynk.server.notifications.mail;

import cc.blynk.utils.properties.MailProperties;
import cc.blynk.utils.properties.Placeholders;
import jakarta.activation.DataHandler;
import jakarta.mail.Authenticator;
import jakarta.mail.Message;
import jakarta.mail.Multipart;
import jakarta.mail.PasswordAuthentication;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import jakarta.mail.util.ByteArrayDataSource;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Sends the mails through any SMTP server. The properties go to Jakarta Mail as they are, so every
 * mail.smtp.* property works. The sender is mail.from ({PRODUCT_NAME} is replaced, a name may be
 * given as "TinkerBlink &lt;server@example.com&gt;"), or mail.smtp.username when mail.from is not
 * set: services like Amazon SES or SparkPost have a username that is not an address.
 *
 * Replaces GMailClient and ThirdPartyMailClient, which did the same with a different sender and
 * were picked by the name of the SMTP host.
 *
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 14.09.16.
 * Modified by Gabriele Lauricella, 2026.
 */
public class SmtpMailClient implements MailClient {

    private static final Logger log = LogManager.getLogger(SmtpMailClient.class);

    private final Session session;
    private final InternetAddress from;

    SmtpMailClient(MailProperties mailProperties, String productName) {
        String username = mailProperties.getSMTPUsername();
        String password = mailProperties.getSMTPPassword();

        log.info("Initializing smtp mail transport. Username : {}. SMTP host : {}:{}",
                username, mailProperties.getSMTPHost(), mailProperties.getSMTPort());

        //used only with mail.smtp.auth=true
        this.session = Session.getInstance(mailProperties, new Authenticator() {
            @Override
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(username, password);
            }
        });
        this.from = makeFrom(mailProperties.getProperty("mail.from"), username, productName);
    }

    private static InternetAddress makeFrom(String mailFrom, String username, String productName) {
        String address = isEmpty(mailFrom) ? username : mailFrom.replace(Placeholders.PRODUCT_NAME, productName);
        if (isEmpty(address)) {
            //Jakarta Mail falls back to the local user and host name
            log.warn("No mail.from and no mail.smtp.username: mails are sent without a sender address.");
            return null;
        }
        try {
            return new InternetAddress(address, true);
        } catch (AddressException e) {
            throw new RuntimeException("Error initializing MailWrapper, wrong sender address. " + e.getMessage());
        }
    }

    private static boolean isEmpty(String value) {
        return value == null || value.isBlank();
    }

    @Override
    public void sendText(String to, String subj, String body) throws Exception {
        MimeMessage message = makeMessage(to, subj);
        message.setContent(body, TEXT_PLAIN_CHARSET_UTF_8);
        send(message, to, subj);
    }

    @Override
    public void sendHtml(String to, String subj, String body) throws Exception {
        MimeMessage message = makeMessage(to, subj);
        message.setContent(body, TEXT_HTML_CHARSET_UTF_8);
        send(message, to, subj);
    }

    @Override
    public void sendHtmlWithAttachment(String to, String subj, String body,
                                       QrHolder[] attachments) throws Exception {
        MimeMessage message = makeMessage(to, subj);

        Multipart multipart = new MimeMultipart();

        MimeBodyPart bodyMessagePart = new MimeBodyPart();
        bodyMessagePart.setContent(body, TEXT_HTML_CHARSET_UTF_8);
        multipart.addBodyPart(bodyMessagePart);

        for (QrHolder qrHolder : attachments) {
            MimeBodyPart attachmentsPart = new MimeBodyPart();
            ByteArrayDataSource source = new ByteArrayDataSource(qrHolder.data, "image/jpeg");
            attachmentsPart.setDataHandler(new DataHandler(source));
            attachmentsPart.setFileName(qrHolder.makeQRFilename());
            multipart.addBodyPart(attachmentsPart);
        }

        message.setContent(multipart);
        send(message, to, subj);
    }

    private MimeMessage makeMessage(String to, String subj) throws Exception {
        MimeMessage message = new MimeMessage(session);
        if (from == null) {
            message.setFrom();
        } else {
            message.setFrom(from);
        }
        message.setRecipients(Message.RecipientType.TO, InternetAddress.parse(to));
        message.setSubject(subj, "UTF-8");
        return message;
    }

    //the body is not logged: it may hold device tokens and password reset links
    private static void send(MimeMessage message, String to, String subj) throws Exception {
        Transport.send(message);
        log.debug("Mail sent to {}. Subj : {}", to, subj);
    }

}
