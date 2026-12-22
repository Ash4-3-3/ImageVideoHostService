package org.ashwin.saas_streamhost.service.social;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.model.SocialAccount;
import org.ashwin.saas_streamhost.service.TokenEncryptionService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

@Component
@RequiredArgsConstructor
public class SocialPublisherSupport {

    private final TokenEncryptionService encryptionService;
    private final ObjectMapper objectMapper;
    private final RestClient restClient = RestClient.create();

    public RestClient client() {
        return restClient;
    }

    public ObjectMapper mapper() {
        return objectMapper;
    }

    public String decryptAccessToken(SocialAccount account) {
        String token = encryptionService.decrypt(account.getEncryptedAccessToken());
        if (token == null || token.isBlank()) {
            throw new IllegalStateException("Missing OAuth access token for " + account.getPlatform());
        }
        return token;
    }

    public JsonNode postJson(String url, String bearerToken, Object body) {
        String raw = restClient.post()
                .uri(url)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(String.class);
        return parseJson(raw);
    }

    public JsonNode postForm(String url, Map<String, String> form) {
        var bodyBuilder = new org.springframework.util.LinkedMultiValueMap<String, String>();
        form.forEach(bodyBuilder::add);
        String raw = restClient.post()
                .uri(url)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(bodyBuilder)
                .retrieve()
                .body(String.class);
        return parseJson(raw);
    }

    public JsonNode getJson(String url, String bearerToken) {
        String raw = restClient.get()
                .uri(url)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken)
                .retrieve()
                .body(String.class);
        return parseJson(raw);
    }

    public JsonNode parseJson(String raw) {
        if (raw == null || raw.isBlank()) {
            return objectMapper.createObjectNode();
        }
        return objectMapper.readTree(raw);
    }
}
