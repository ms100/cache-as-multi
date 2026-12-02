package io.github.ms100.cacheasmulti.cache;

import io.github.ms100.cacheasmulti.cache.annotation.CacheAsMulti;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.context.annotation.Import;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

@SpringBootTest(properties = "spring.cache.type=simple")
@Import(CacheAsMultiConditionTest.ConditionalService.class)
class CacheAsMultiConditionTest {

    private static final String CACHE_NAME = "per-item-condition";
    private static final String PUT_CACHE_NAME = "per-item-condition-put";

    @Autowired
    private CacheManager cacheManager;

    @Autowired
    private ConditionalService service;

    private Cache cache;

    @BeforeEach
    void clearCache() {
        cache = Objects.requireNonNull(cacheManager.getCache(CACHE_NAME));
        cache.clear();
    }

    @Test
    void cacheableReturnsAllValuesAndCachesOnlyEligibleItems() {
        List<Integer> ids = Arrays.asList(1, 2);
        Map<Integer, String> expected = new HashMap<>();
        expected.put(1, "value-1");
        expected.put(2, "value-2");

        assertEquals(expected, service.load(ids));
        assertEquals("value-2", cache.get(2, String.class));
        assertNull(cache.get(1));

        cache.put(1, "stale-1");
        cache.put(2, "cached-2");
        expected.put(2, "cached-2");
        assertEquals(expected, service.load(ids));
        assertEquals(Collections.singletonList(1), service.lastLoadIds());
        assertEquals("stale-1", cache.get(1, String.class));
    }

    @Test
    void cachePutStillRunsTheMethodWhenEveryItemIsIneligible() {
        cache.put(1, "old-1");

        assertEquals(Collections.singletonMap(1, "value-1"), service.put(Collections.singletonList(1)));
        assertEquals("old-1", cache.get(1, String.class));
    }

    @Test
    void cachePutEvaluatesConditionWithEachResult() {
        cache.put(1, "old-1");
        cache.put(2, "old-2");

        service.putByResult(Arrays.asList(1, 2));

        assertEquals("old-1", cache.get(1, String.class));
        assertEquals("value-2", cache.get(2, String.class));
    }

    @Test
    void resultDependentCachePutInvokesMethodEvenOnFullCacheHit() {
        cache.put(1, "cached-1");
        cache.put(2, "cached-2");
        Cache putCache = Objects.requireNonNull(cacheManager.getCache(PUT_CACHE_NAME));
        putCache.clear();

        Map<Integer, String> result = service.loadAndPutByResult(Arrays.asList(1, 2));

        assertEquals("value-1", result.get(1));
        assertEquals("value-2", result.get(2));
        assertNull(putCache.get(1));
        assertEquals("value-2", putCache.get(2, String.class));
    }

    @Test
    void cacheEvictEvaluatesConditionWithEachResult() {
        cache.put(1, "old-1");
        cache.put(2, "old-2");

        service.evictByResult(Arrays.asList(1, 2));

        assertEquals("old-1", cache.get(1, String.class));
        assertNull(cache.get(2));
    }

    static class ConditionalService {
        private List<Integer> lastLoadIds;

        @Cacheable(cacheNames = CACHE_NAME, condition = "#p0 % 2 == 0")
        public Map<Integer, String> load(@CacheAsMulti List<Integer> ids) {
            lastLoadIds = ids;
            return values(ids);
        }

        public List<Integer> lastLoadIds() {
            return lastLoadIds;
        }

        @CachePut(cacheNames = CACHE_NAME, condition = "#p0 % 2 == 0")
        public Map<Integer, String> put(@CacheAsMulti List<Integer> ids) {
            return values(ids);
        }

        @CachePut(cacheNames = CACHE_NAME, condition = "#result == 'value-2'")
        public Map<Integer, String> putByResult(@CacheAsMulti List<Integer> ids) {
            return values(ids);
        }

        @Caching(cacheable = @Cacheable(cacheNames = CACHE_NAME),
                put = @CachePut(cacheNames = PUT_CACHE_NAME, condition = "#result == 'value-2'"))
        public Map<Integer, String> loadAndPutByResult(@CacheAsMulti List<Integer> ids) {
            return values(ids);
        }

        @CacheEvict(cacheNames = CACHE_NAME, condition = "#result == 'value-2'")
        public Map<Integer, String> evictByResult(@CacheAsMulti List<Integer> ids) {
            return values(ids);
        }

        private Map<Integer, String> values(List<Integer> ids) {
            Map<Integer, String> values = new HashMap<>();
            ids.forEach(id -> values.put(id, "value-" + id));
            return values;
        }
    }
}
