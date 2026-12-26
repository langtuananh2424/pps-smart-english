package com.pps.smartenglish.media.service;

import com.pps.smartenglish.media.config.MediaProperties;
import java.time.Duration;

/** Giá trị mặc định của app.media.external cho test dựng MediaProperties bằng tay. */
final class MediaPropertiesFixtures {

    static final MediaProperties.External EXTERNAL =
            new MediaProperties.External(Duration.ofSeconds(5), Duration.ofSeconds(10), Duration.ofSeconds(30), 3, 20_971_520);

    private MediaPropertiesFixtures() {}
}
