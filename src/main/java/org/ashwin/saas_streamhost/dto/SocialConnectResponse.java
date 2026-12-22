package org.ashwin.saas_streamhost.dto;

public record SocialConnectResponse(
        boolean sandboxConnected,
        String authorizationUrl,
        SocialAccountResponse account
) {}
