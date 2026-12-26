package com.pps.smartenglish.retention.api;

import com.pps.smartenglish.profile.dto.StatsResponse;

public interface StatsReader {

    StatsResponse stats(long userId);
}
