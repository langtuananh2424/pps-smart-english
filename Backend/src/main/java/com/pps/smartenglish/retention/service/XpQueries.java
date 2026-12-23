package com.pps.smartenglish.retention.service;

import com.pps.smartenglish.retention.api.XpReader;
import com.pps.smartenglish.retention.repository.XpEventRepository;
import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
class XpQueries implements XpReader {

    private final XpEventRepository events;

    XpQueries(XpEventRepository events) {
        this.events = events;
    }

    @Override
    public List<XpGain> gains(long userId, Collection<String> sources, Collection<Long> refIds) {
        return events.findByUserIdAndSourceInAndRefIdIn(userId, sources, refIds).stream()
                .map(e -> new XpGain(e.getRefId(), e.getXp())).toList();
    }
}
