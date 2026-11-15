package com.yy.rbac.permission;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 把缓存失效推迟到事务提交之后。
 * <p>如果事务还没提交就删缓存，另一个请求可能立刻回源读到旧数据并回填，缓存就会脏到 TTL 过期。
 * 事务提交后再删，才能保证下一次回源读到新数据。
 */
public final class AfterCommit {

    private AfterCommit() {
    }

    public static void run(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }
}
