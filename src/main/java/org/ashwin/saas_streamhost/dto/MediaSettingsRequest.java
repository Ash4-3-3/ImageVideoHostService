package org.ashwin.saas_streamhost.dto;

import org.ashwin.saas_streamhost.model.Visibility;

public record MediaSettingsRequest(
        Visibility visibility,
        String allowedEmbedDomains
) {}
