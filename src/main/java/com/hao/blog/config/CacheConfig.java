package com.hao.blog.config;

import com.hao.blog.post.application.PostView;
import io.lettuce.core.ClientOptions;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.data.redis.autoconfigure.LettuceClientOptionsBuilderCustomizer;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.support.NoOpCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;

@Configuration
@EnableCaching
@EnableConfigurationProperties(CacheProperties.class)
public class CacheConfig implements CachingConfigurer {

    @Bean
    @Override
    public CacheErrorHandler errorHandler() {
        return new ResilientCacheErrorHandler();
    }

    @Bean
    CacheManager cacheManager(
            RedisConnectionFactory connectionFactory,
            CacheProperties properties
    ) {
        if (!properties.enabled()) {
            return new NoOpCacheManager();
        }

        RedisCacheConfiguration postConfig =
                RedisCacheConfiguration.defaultCacheConfig()
                        .entryTtl(properties.ttl())
                        .disableCachingNullValues()
                        .serializeValuesWith(
                                RedisSerializationContext.SerializationPair
                                        .fromSerializer(
                                                new JacksonJsonRedisSerializer<>(
                                                        PostView.class
                                                )
                                        )
                        );

        /*
         * By default, Redis writes finish in the background. A reader could
         * then still get the old post right after an update, and a failed
         * write would never reach ResilientCacheErrorHandler.
         */
        RedisCacheWriter writer = RedisCacheWriter.create(
                connectionFactory,
                RedisCacheWriter.RedisCacheWriterConfigurer::immediateWrites
        );

        return RedisCacheManager.builder(writer)
                .withCacheConfiguration("posts", postConfig)
                .build();
    }

    /*
     * Without this, commands wait for a lost connection to come back, and
     * every reader waits with them.
     */
    @Bean
    LettuceClientOptionsBuilderCustomizer failFastWhenDisconnected() {
        return options -> options.disconnectedBehavior(
                ClientOptions.DisconnectedBehavior.REJECT_COMMANDS
        );
    }
}
