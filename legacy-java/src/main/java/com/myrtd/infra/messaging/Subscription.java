package com.myrtd.infra.messaging;

/** 订阅句柄；关闭以取消订阅并释放后端资源。 */
public interface Subscription extends AutoCloseable {
    @Override
    void close();
}
