package com.pps.smartenglish.ai.provider;

import java.time.Duration;

/** Handler chưa làm được việc vì phải chờ job khác (chưa lỗi gì): job về PENDING chạy lại sau delay và không tốn lượt thử. */
public class AiJobDeferred extends AiCallException {

    private final transient Duration delay;

    public AiJobDeferred(String message, Duration delay) {
        super(true, message, null, null);
        this.delay = delay;
    }

    public Duration delay() { return delay; }
}
