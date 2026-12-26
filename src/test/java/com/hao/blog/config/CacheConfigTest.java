package com.hao.blog.config;

import org.junit.jupiter.api.Test;
import org.springframework.cache.CacheManager;
import org.springframework.cache.support.NoOpCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class CacheConfigTest {

    @Test
    void cacheDisabled_neverTouchesRedis() {
        RedisConnectionFactory redis =
                mock(RedisConnectionFactory.class);

        CacheManager cacheManager =
                new CacheConfig().cacheManager(
                        redis,
                        new CacheProperties(false, Duration.ofMinutes(5))
                );

        assertThat(cacheManager).isInstanceOf(NoOpCacheManager.class);
        verifyNoInteractions(redis);
    }
}
