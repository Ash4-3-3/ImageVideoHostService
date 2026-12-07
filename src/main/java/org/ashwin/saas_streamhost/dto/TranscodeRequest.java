package org.ashwin.saas_streamhost.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class TranscodeRequest {

    private List<String> renditions;
    private Boolean generateThumbnail = Boolean.TRUE;
}
