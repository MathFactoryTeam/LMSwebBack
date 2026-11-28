package com.academy.lms.chat;

import com.academy.lms.chat.ChatDtos.ChatUsageView;
import com.academy.lms.global.config.AppProperties;
import com.academy.lms.global.error.BusinessException;
import com.academy.lms.global.error.ErrorCode;
import java.time.Clock;
import java.time.LocalDate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class ChatQuotaService {

    private final ChatUsageRepository usageRepository;
    private final AppProperties.Chat properties;
    private final TransactionTemplate tx;
    private final Clock clock;

    public ChatQuotaService(ChatUsageRepository usageRepository, AppProperties.Chat properties,
                            PlatformTransactionManager transactionManager, Clock clock) {
        this.usageRepository = usageRepository;
        this.properties = properties;
        this.tx = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /**
     * 오늘 사용 횟수를 1 올린다. 한도를 넘으면 CHAT_LIMIT_EXCEEDED.
     * 오늘 첫 호출이면 행을 만들고, 두 요청이 동시에 만들려다 충돌하면 UPDATE로 다시 시도한다.
     */
    public void consume(Long memberId) {
        LocalDate today = LocalDate.now(clock);
        int limit = properties.dailyLimit();
        for (int attempt = 0; attempt < 2; attempt++) {
            Integer updated = tx.execute(status -> usageRepository.increment(memberId, today, limit));
            if (updated != null && updated > 0) {
                return;
            }
            Boolean exists = tx.execute(status -> usageRepository.existsById(new ChatUsageId(memberId, today)));
            if (Boolean.TRUE.equals(exists)) {
                throw new BusinessException(ErrorCode.CHAT_LIMIT_EXCEEDED);
            }
            if (limit < 1) {
                throw new BusinessException(ErrorCode.CHAT_LIMIT_EXCEEDED);
            }
            try {
                tx.executeWithoutResult(status -> usageRepository.saveAndFlush(ChatUsage.first(memberId, today)));
                return;
            } catch (DataIntegrityViolationException e) {
                // 다른 요청이 먼저 행을 만들었다. 다음 반복에서 UPDATE로 올린다
            }
        }
        throw new BusinessException(ErrorCode.CONCURRENT_UPDATE);
    }

    public ChatUsageView usage(Long memberId) {
        LocalDate today = LocalDate.now(clock);
        Integer used = tx.execute(status -> usageRepository.findById(new ChatUsageId(memberId, today))
                .map(ChatUsage::getRequestCount)
                .orElse(0));
        return new ChatUsageView(used == null ? 0 : used, properties.dailyLimit());
    }
}
