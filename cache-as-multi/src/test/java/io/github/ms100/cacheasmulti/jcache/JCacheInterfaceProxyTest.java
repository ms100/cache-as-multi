package io.github.ms100.cacheasmulti.jcache;

import io.github.ms100.cacheasmulti.cache.annotation.CacheAsMulti;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import javax.cache.annotation.CacheRemove;
import javax.cache.annotation.CacheResult;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {"spring.cache.type=simple", "spring.aop.proxy-target-class=false"})
@Import(JCacheInterfaceProxyTest.Config.class)
class JCacheInterfaceProxyTest {
    private static final String CACHE_NAME = "jcache-interface-proxy";

    @Autowired
    private ProxyService service;

    @Autowired
    private CacheManager cacheManager;

    private Cache cache;

    @BeforeEach
    void clearCache() {
        assertTrue(AopUtils.isJdkDynamicProxy(service));
        cache = Objects.requireNonNull(cacheManager.getCache(CACHE_NAME));
        cache.clear();
    }

    @Test
    void batchResultSharesSingleEntriesThroughInterfaceProxy() {
        assertEquals("single-1", service.find(1));

        Map<Integer, String> results = service.findAll(Arrays.asList(1, 2));

        assertEquals(Collections.singletonList(2), service.lastBatchIds());
        assertEquals(2, results.size());
        assertEquals("single-1", results.get(1));
        assertEquals("batch-2", results.get(2));
        assertEquals("batch-2", service.find(2));
    }

    @Test
    void batchRemoveEvictsSingleEntriesThroughInterfaceProxy() {
        service.find(1);
        service.find(2);

        service.removeAll(Arrays.asList(1, 2));

        assertNull(cache.get(1));
        assertNull(cache.get(2));
    }

    @TestConfiguration
    static class Config {
        @Bean
        ProxyService proxyService() {
            return new ProxyServiceImpl();
        }
    }

    public interface ProxyService {
        String find(int id);

        Map<Integer, String> findAll(List<Integer> ids);

        void removeAll(List<Integer> ids);

        List<Integer> lastBatchIds();
    }

    public static class ProxyServiceImpl implements ProxyService {
        private List<Integer> lastBatchIds;

        @Override
        @CacheResult(cacheName = CACHE_NAME)
        public String find(int id) {
            return "single-" + id;
        }

        @Override
        @CacheResult(cacheName = CACHE_NAME)
        public Map<Integer, String> findAll(@CacheAsMulti List<Integer> ids) {
            lastBatchIds = new ArrayList<>(ids);
            return ids.stream().collect(Collectors.toMap(Function.identity(), id -> "batch-" + id));
        }

        @Override
        @CacheRemove(cacheName = CACHE_NAME)
        public void removeAll(@CacheAsMulti List<Integer> ids) {
        }

        @Override
        public List<Integer> lastBatchIds() {
            return lastBatchIds;
        }
    }
}
