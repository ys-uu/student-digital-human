package com.edu.aitutor.module.track.service;

import com.edu.aitutor.module.track.entity.TrackEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 埋点事件缓冲队列（采集接口 → 消费器之间的解耦层）。
 *
 * <p>采集接口收到事件后先落库，再 offer 到这里；微批消费器每秒 drain 一次写 Redis。
 * 队列有界（10000），满了直接丢弃并计数，绝不阻塞请求线程——这是反压的基本形态。</p>
 */
@Slf4j
@Service
public class TrackQueueService {

    private static final int CAPACITY = 10000;

    private final BlockingQueue<TrackEvent> queue = new LinkedBlockingQueue<>(CAPACITY);

    /** 队列满被丢弃的事件数（反压观测指标） */
    private final AtomicLong droppedCount = new AtomicLong(0);

    /**
     * 投递一条事件到队列。队列满返回 false（丢弃），不抛异常、不阻塞。
     */
    public boolean offer(TrackEvent event) {
        boolean ok = queue.offer(event);
        if (!ok) {
            droppedCount.incrementAndGet();
        }
        return ok;
    }

    /**
     * 微批消费：最多取出 max 条，队列为空返回空列表。
     */
    public List<TrackEvent> drain(int max) {
        List<TrackEvent> batch = new ArrayList<>(Math.min(max, 256));
        queue.drainTo(batch, max);
        return batch;
    }

    public long getDroppedCount() {
        return droppedCount.get();
    }

    public int size() {
        return queue.size();
    }
}
