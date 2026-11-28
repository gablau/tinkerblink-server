package cc.blynk.server.notifications.push;

import cc.blynk.server.notifications.push.enums.Priority;
import cc.blynk.utils.properties.Placeholders;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.netty.handler.codec.http.HttpHeaderNames;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.asynchttpclient.AsyncCompletionHandler;
import org.asynchttpclient.AsyncHttpClient;
import org.asynchttpclient.BoundRequestBuilder;
import org.asynchttpclient.Response;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.regex.Pattern;

/**
 * Sends push notifications through a ntfy server (https://ntfy.sh), one topic per project.
 * Messages are published as JSON, so non-ASCII titles and bodies are kept as they are.
 *
 * Created by Gabriele Lauricella, 2026.
 */
public class NtfyWrapper {

    private static final Logger log = LogManager.getLogger(NtfyWrapper.class);

    private static final Pattern VALID_TOPIC = Pattern.compile("[-_A-Za-z0-9]{1,64}");
    private static final int NTFY_PRIORITY_DEFAULT = 3;
    private static final int NTFY_PRIORITY_HIGH = 4;

    private final AsyncHttpClient httpclient;
    private final String url;
    private final String authorization;
    private final String topicTemplate;
    private final String titleTemplate;
    private final String productName;
    private final ObjectMapper mapper = new ObjectMapper();

    /**
     * @param accessToken ntfy access token; when empty, user and password are used (basic auth)
     */
    public NtfyWrapper(String url, String accessToken, String user, String password,
                       String topicTemplate, String titleTemplate,
                       String productName, AsyncHttpClient httpclient) {
        this.url = isEmpty(url) ? null : url;
        this.authorization = authorization(accessToken, user, password);
        this.topicTemplate = topicTemplate;
        this.titleTemplate = titleTemplate;
        this.productName = productName;
        this.httpclient = httpclient;
    }

    public void send(int dashId, String dashName, Priority priority, String body) {
        if (url == null) {
            log.debug("Push not sent: ntfy.url is not configured.");
            return;
        }

        String topic = topic(dashId);
        if (!VALID_TOPIC.matcher(topic).matches()) {
            log.error("Push not sent: invalid ntfy topic '{}'. Check ntfy.topic in server.properties.", topic);
            return;
        }

        String json;
        try {
            json = toJson(topic, title(dashId, dashName), body, priority);
        } catch (JsonProcessingException e) {
            log.error("Push not sent: error building the ntfy message.", e);
            return;
        }

        BoundRequestBuilder request = httpclient.preparePost(url)
                .setHeader(HttpHeaderNames.CONTENT_TYPE, "application/json; charset=utf-8")
                .setBody(json);
        if (authorization != null) {
            request.setHeader(HttpHeaderNames.AUTHORIZATION, authorization);
        }
        request.execute(new AsyncCompletionHandler<Response>() {
            @Override
            public Response onCompleted(Response response) {
                if (response.getStatusCode() != 200) {
                    log.error("Error sending push to ntfy topic '{}'. Status {}.", topic, response.getStatusCode());
                }
                return response;
            }

            @Override
            public void onThrowable(Throwable t) {
                log.error("Error sending push to ntfy topic '{}'. Reason {}", topic, t.getMessage());
            }
        });
    }

    private static String authorization(String accessToken, String user, String password) {
        if (!isEmpty(accessToken)) {
            return "Bearer " + accessToken;
        }
        if (!isEmpty(user)) {
            String credentials = user + ":" + (password == null ? "" : password);
            return "Basic " + Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
        }
        return null;
    }

    private static boolean isEmpty(String value) {
        return value == null || value.isEmpty();
    }

    String topic(int dashId) {
        return topicTemplate.replace(Placeholders.DASH_ID, String.valueOf(dashId));
    }

    String title(int dashId, String dashName) {
        return titleTemplate
                .replace(Placeholders.DASH_NAME, dashName == null ? "" : dashName)
                .replace(Placeholders.DASH_ID, String.valueOf(dashId))
                .replace(Placeholders.PRODUCT_NAME, productName);
    }

    String toJson(String topic, String title, String body, Priority priority) throws JsonProcessingException {
        ObjectNode message = mapper.createObjectNode();
        message.put("topic", topic);
        if (!title.isEmpty()) {
            message.put("title", title);
        }
        message.put("message", body);
        message.put("priority", priority == Priority.high ? NTFY_PRIORITY_HIGH : NTFY_PRIORITY_DEFAULT);
        return mapper.writeValueAsString(message);
    }

}
