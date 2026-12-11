package io.github.ms100.cacheasmulti.jcache.interceptor;

import io.github.ms100.cacheasmulti.cache.EnhancedCache;
import io.github.ms100.cacheasmulti.util.CollectionUtils;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.interceptor.CacheOperationInvoker;

import javax.cache.annotation.CachePut;
import java.util.AbstractMap.SimpleImmutableEntry;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionStage;

/**
 * @author zhumengshuai
 */
@Slf4j
class CachePutAsMultiInterceptor extends AbstractJCacheAsMultiInterceptor<CachePutAsMultiOperation, CachePut> {

    public CachePutAsMultiInterceptor(CacheErrorHandler errorHandler) {
        super(errorHandler);
    }

    @Override
    @SneakyThrows
    public Object invoke(CacheAsMultiOperationContext<CachePutAsMultiOperation, CachePut> context, CacheOperationInvoker invoker) {
        CachePutAsMultiOperation multiOperation = context.getMultiOperation();
        boolean earlyPut = multiOperation.isEarlyPut();

        if (earlyPut) {
            cacheValues(context);
        }

        try {
            Object result = invoker.invoke();
            if (!earlyPut && multiOperation.isReturnCompletionStage() && result instanceof CompletionStage<?>) {
                List<Map.Entry<?, ?>> entries = snapshotEntries((Map<?, ?>) context.getCacheAsMultiArg());
                return multiOperation.mapCompletionStage((CompletionStage<?>) result, value -> {
                    cacheValues(context, entries);
                    return value;
                }, failure -> {
                    if (multiOperation.getExceptionTypeFilter().match(failure.getClass())) {
                        cacheValues(context, entries);
                    }
                });
            }
            if (!earlyPut) {
                cacheValues(context);
            }
            return result;
        } catch (CacheOperationInvoker.ThrowableWrapper ex) {
            Throwable original = ex.getOriginal();
            if (!earlyPut && multiOperation.getExceptionTypeFilter().match(original.getClass())) {
                cacheValues(context);
            }
            throw ex;
        }
    }

    protected void cacheValues(CacheAsMultiOperationContext<CachePutAsMultiOperation, CachePut> context) {
        Map<?, ?> values = (Map<?, ?>) context.getCacheAsMultiArg();
        cacheValues(context, values == null ? null : values.entrySet());
    }

    private static List<Map.Entry<?, ?>> snapshotEntries(Map<?, ?> values) {
        if (CollectionUtils.isEmpty(values)) {
            return Collections.emptyList();
        }

        List<Map.Entry<?, ?>> entries = new ArrayList<>(values.size());
        values.forEach((key, value) -> entries.add(new SimpleImmutableEntry<>(key, value)));
        return entries;
    }

    private void cacheValues(CacheAsMultiOperationContext<CachePutAsMultiOperation, CachePut> context,
                             Collection<? extends Map.Entry<?, ?>> entries) {
        if (CollectionUtils.isEmpty(entries)) {
            return;
        }

        Map<Object, Object> keyValueMap = CollectionUtils.newHashMap(entries.size());
        for (Map.Entry<?, ?> entry : entries) {
            keyValueMap.put(context.generateKey(entry.getKey()), entry.getValue());
        }

        EnhancedCache cache = resolveCache(context);
        if (log.isTraceEnabled()) {
            log.trace("Store key-value map " + keyValueMap + " for operation " + context.getOperation());
        }
        doMultiPut(cache, keyValueMap);
    }

}

