package cc.blynk.server.notifications.mail;

import cc.blynk.utils.QRCodeUtil;
import cc.blynk.utils.properties.MailProperties;
import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.ServerSetupTest;
import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.MessagingException;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.internet.ContentType;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Collections;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * Sends real mails to an SMTP server started inside the test (GreenMail) and checks what arrives.
 *
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 06.04.15.
 * Modified by Gabriele Lauricella, 2026.
 */
public class MailWrapperTest {

    private static final String PRODUCT_NAME = "TinkerBlink";
    private static final String SERVER_ADDRESS = "server@example.com";
    private static final String USER_ADDRESS = "user@example.com";

    private GreenMail smtpServer;

    @Before
    public void startSmtpServer() {
        smtpServer = new GreenMail(ServerSetupTest.SMTP.dynamicPort());
        smtpServer.start();
    }

    @After
    public void stopSmtpServer() {
        smtpServer.stop();
    }

    //only the properties given here: the mail.properties in the jar (Gmail, STARTTLS) is dropped
    private MailProperties mailProperties(String username) {
        MailProperties properties = new MailProperties(Collections.emptyMap());
        properties.clear();
        properties.setProperty("mail.smtp.host", "127.0.0.1");
        properties.setProperty("mail.smtp.port", String.valueOf(smtpServer.getSmtp().getPort()));
        properties.setProperty("mail.smtp.auth", "false");
        properties.setProperty("mail.smtp.connectiontimeout", "5000");
        properties.setProperty("mail.smtp.timeout", "5000");
        if (username != null) {
            properties.setProperty("mail.smtp.username", username);
        }
        return properties;
    }

    private MimeMessage onlyReceivedMessage() {
        assertTrue(smtpServer.waitForIncomingEmail(5000, 1));
        MimeMessage[] messages = smtpServer.getReceivedMessages();
        assertEquals(1, messages.length);
        return messages[0];
    }

    @Test
    public void sendTextWithTheUsernameAsSender() throws Exception {
        MailWrapper mailWrapper = new MailWrapper(mailProperties(SERVER_ADDRESS), PRODUCT_NAME);
        mailWrapper.sendText(USER_ADDRESS, "Città e perché €", "Auth Token : 123\nàèìòù\n");

        MimeMessage message = onlyReceivedMessage();
        assertEquals(new InternetAddress(SERVER_ADDRESS), message.getFrom()[0]);
        assertEquals(new InternetAddress(USER_ADDRESS), message.getAllRecipients()[0]);
        assertEquals("Città e perché €", message.getSubject());
        assertTrue(message.isMimeType("text/plain"));
        assertEquals("UTF-8", new ContentType(message.getContentType()).getParameter("charset"));
        //the line break at the end merges with the end of the SMTP data
        assertEquals("Auth Token : 123\nàèìòù",
                ((String) message.getContent()).replace("\r\n", "\n").stripTrailing());
    }

    @Test
    public void sendHtml() throws Exception {
        MailWrapper mailWrapper = new MailWrapper(mailProperties(SERVER_ADDRESS), PRODUCT_NAME);
        mailWrapper.sendHtml(USER_ADDRESS, "Template ID", "<b>TMPL123</b>");

        MimeMessage message = onlyReceivedMessage();
        assertTrue(message.isMimeType("text/html"));
        assertEquals("<b>TMPL123</b>", ((String) message.getContent()).trim());
    }

    //Amazon SES and SparkPost: the username is not an address, the sender comes from mail.from
    @Test
    public void mailFromIsTheSenderWithTheProductName() throws Exception {
        MailProperties properties = mailProperties("AKIAEXAMPLE");
        properties.setProperty("mail.from", "{PRODUCT_NAME} <" + SERVER_ADDRESS + ">");
        MailWrapper mailWrapper = new MailWrapper(properties, PRODUCT_NAME);
        mailWrapper.sendText(USER_ADDRESS, "Hello", "Body");

        InternetAddress from = (InternetAddress) onlyReceivedMessage().getFrom()[0];
        assertEquals(SERVER_ADDRESS, from.getAddress());
        assertEquals(PRODUCT_NAME, from.getPersonal());
    }

    //the password reset mail: the HTML body and the QR code, nothing else
    @Test
    public void resetMailHasOnlyTheQrAttachment() throws Exception {
        byte[] qr = QRCodeUtil.jpg("tinkerblink://restore?token=123", 250);
        MailWrapper mailWrapper = new MailWrapper(mailProperties(SERVER_ADDRESS), PRODUCT_NAME);
        mailWrapper.sendWithAttachment(USER_ADDRESS, "Password restoration", "<a href=\"x\">Reset</a>",
                new ResetQrHolder("resetPassQr.jpg", qr));

        MimeMessage message = onlyReceivedMessage();
        Multipart multipart = (Multipart) message.getContent();
        assertEquals(2, multipart.getCount());

        Part body = multipart.getBodyPart(0);
        assertTrue(body.isMimeType("text/html"));
        assertEquals("<a href=\"x\">Reset</a>", ((String) body.getContent()).trim());

        Part attachment = multipart.getBodyPart(1);
        assertTrue(attachment.isMimeType("image/jpeg"));
        assertEquals("resetPassQr.jpg", attachment.getFileName());
        assertArrayEquals(qr, readAll(attachment.getInputStream()));
    }

    @Test
    public void loginWithThePassword() throws Exception {
        smtpServer.setUser(SERVER_ADDRESS, SERVER_ADDRESS, "secret");
        MailProperties properties = mailProperties(SERVER_ADDRESS);
        properties.setProperty("mail.smtp.auth", "true");
        properties.setProperty("mail.smtp.password", "secret");
        new MailWrapper(properties, PRODUCT_NAME).sendText(USER_ADDRESS, "Hello", "Body");

        assertEquals(new InternetAddress(SERVER_ADDRESS), onlyReceivedMessage().getFrom()[0]);
    }

    @Test
    public void wrongPasswordIsRefused() {
        smtpServer.setUser(SERVER_ADDRESS, SERVER_ADDRESS, "secret");
        MailProperties properties = mailProperties(SERVER_ADDRESS);
        properties.setProperty("mail.smtp.auth", "true");
        properties.setProperty("mail.smtp.password", "wrong");
        MailWrapper mailWrapper = new MailWrapper(properties, PRODUCT_NAME);

        assertThrows(AuthenticationFailedException.class,
                () -> mailWrapper.sendText(USER_ADDRESS, "Hello", "Body"));
        assertEquals(0, smtpServer.getReceivedMessages().length);
    }

    //the certificate of the SMTP server is checked: no trust for the host is added
    @Test
    public void smtpHostIsNotTrustedBlindly() {
        MailProperties properties = mailProperties(SERVER_ADDRESS);
        new MailWrapper(properties, PRODUCT_NAME);
        assertFalse(properties.containsKey("mail.smtp.ssl.trust"));
    }

    //by default the connection must switch to TLS: over a plain connection no password and no mail go out
    @Test
    public void starttlsIsRequiredByDefault() {
        assertEquals("true", new MailProperties(Collections.emptyMap()).getProperty("mail.smtp.starttls.required"));

        MailProperties properties = mailProperties(SERVER_ADDRESS);
        properties.setProperty("mail.smtp.starttls.required", "true");
        MailWrapper mailWrapper = new MailWrapper(properties, PRODUCT_NAME);

        assertThrows(MessagingException.class, () -> mailWrapper.sendText(USER_ADDRESS, "Hello", "Body"));
        assertEquals(0, smtpServer.getReceivedMessages().length);
    }

    @Test
    public void withoutSenderTheLocalAddressIsUsed() throws Exception {
        MailWrapper mailWrapper = new MailWrapper(mailProperties(null), PRODUCT_NAME);
        mailWrapper.sendText(USER_ADDRESS, "Hello", "Body");

        MimeMessage message = onlyReceivedMessage();
        assertEquals(new InternetAddress(USER_ADDRESS), message.getAllRecipients()[0]);
        assertEquals(1, message.getFrom().length);
    }

    private static byte[] readAll(InputStream inputStream) throws Exception {
        try (inputStream; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            inputStream.transferTo(out);
            return out.toByteArray();
        }
    }

}
