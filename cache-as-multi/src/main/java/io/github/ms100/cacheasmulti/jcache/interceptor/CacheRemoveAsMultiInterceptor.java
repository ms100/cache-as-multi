package io.github.ms100.cacheasmulti.jcache.interceptor;

import io.github.ms100.cacheasmulti.cache.EnhancedCache;
import io.github.ms100.cacheasmulti.util.CollectionUtils;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.interceptor.CacheOperationInvoker;

import javax.cache.annotation.CacheRemove;
import java.util.ArrayList;
import java.util.Collection;
import java.util.concurrent.CompletionStage;

/**
 * @author zhumengshuai
 */
@Slf4j
class CacheRemoveAsMultiInterceptor extends AbstractJCacheAsMultiInterceptor<CacheRemoveAsMultiOperation, CacheRemove> {

    public CacheRemoveAsMultiInterceptor(CacheErrorHandler errorHandler) {
        super(errorHandler);
    }

    @Override
    @SneakyThrows
    public Object invoke(CacheAsMultiOperationContext<CacheRemoveAsMultiOperation, CacheRemove> context, CacheOperationInvoker invoker) {
        CacheRemoveAsMultiOperation multiOperation = context.getMultiOperation();
        boolean earlyRemove = multiOperation.isEarlyRemove();
        Collection<?> ids = (Collection<?>) context.getCacheAsMultiArg();

        if (earlyRemove) {
            removeValues(context, ids);
        }

        try {
            Object result = invoker.invoke();
            if (!earlyRemove && multiOperation.isReturnCompletionStage() && result instanceof CompletionStage<?>) {
                Collection<?> snapshot = ids == null ? null : new ArrayList<>(ids);
                return multiOperation.mapCompletionStage((CompletionStage<?>) result, value -> {
                    removeValues(context, snapshot);
                    return value;
                }, failure -> {
                    if (multiOperation.getExceptionTypeFilter().match(failure.getClass())) {
                        removeValues(context, snapshot);
                    }
                });
            }
            if (!earlyRemove) {
                removeValues(context, ids);
            }
            return result;
        } catch (CacheOperationInvoker.ThrowableWrapper wrapperException) {
            Throwable ex = wrapperException.getOriginal();
            if (!earlyRemove && multiOperation.getExceptionTypeFilter().match(ex.getClass())) {
                removeValues(context, ids);
            }
            throw wrapperException;
        }
    }

    private void removeValues(CacheAsMultiOperationContext<CacheRemoveAsMultiOperation, CacheRemove> context,
                              Collection<?> ids) {
        if (CollectionUtils.isEmpty(ids)) {
            return;
        }

        Collection<Object> keys = new ArrayList<>(ids.size());
        ids.forEach(argItem -> keys.add(context.generateKey(argItem)));

        EnhancedCache cache = resolveCache(context);
        if (log.isTraceEnabled()) {
            log.trace("Evict keys " + keys + " for operation " + context.getOperation());
        }
        doMultiEvict(cache, keys);
    }
}

