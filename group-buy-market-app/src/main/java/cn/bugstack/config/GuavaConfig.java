package cn.bugstack.config;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.TimeUnit;

@Configuration
public class GuavaConfig {
    @Value("${goole.cache.localCache.expire-after-write}")
    private int expireAfterWrite;
    @Value("${goole.cache.localCache.expire-after-access}")
    private int expireAfterAccess;
    @Value("${goole.cache.localCache.max-imum-size}")
    private int maximumSize;
    @Bean(name = "localCache")
    public Cache<String, String> localCache() {
        return CacheBuilder.newBuilder()
                .expireAfterWrite(expireAfterWrite, TimeUnit.MINUTES) // 写入expireAfterWrite时间后过期
                .expireAfterAccess(maximumSize, TimeUnit.MINUTES)  // 访问后2分钟过期
                .maximumSize(maximumSize)
                .recordStats()  // 开启统计
                .build();
    }

}
