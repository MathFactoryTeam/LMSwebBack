package com.academy.lms.global.cache;

import java.util.function.Supplier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 캐시를 거치는 조회 메서드에는 @Transactional 을 붙이지 않는다.
 * 읽기 전용 트랜잭션은 시작하는 순간 DB 커넥션을 잡기 때문에, 캐시에 있어도 커넥션 풀을 쓰게 된다.
 * 캐시에 없을 때만 이 헬퍼로 짧은 읽기 트랜잭션을 연다.
 */
@Component
public class ReadTx {

    private final TransactionTemplate template;

    public ReadTx(PlatformTransactionManager transactionManager) {
        this.template = new TransactionTemplate(transactionManager);
        this.template.setReadOnly(true);
    }

    public <T> T run(Supplier<T> work) {
        return template.execute(status -> work.get());
    }
}
