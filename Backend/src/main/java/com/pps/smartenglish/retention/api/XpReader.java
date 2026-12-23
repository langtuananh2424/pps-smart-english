package com.pps.smartenglish.retention.api;

import java.util.Collection;
import java.util.List;

public interface XpReader {

    record XpGain(Long refId, int xp) {}

    List<XpGain> gains(long userId, Collection<String> sources, Collection<Long> refIds);
}
