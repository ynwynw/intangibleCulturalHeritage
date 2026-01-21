package org.example.springboot.dto.ai;

import com.alibaba.fastjson2.JSON;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * @Author: Ynw
 * @Date: 2025/12/22/20:45
 * @Description:
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class SessionManager {
    private final StringRedisTemplate redisTemplate;

    @Value("${tongyi.qianwen.session.expire-minutes:60}")
    private Integer expireMinutes;

    // Redis Key前缀
    private static final String SESSION_KEY_PREFIX = "tongyi:chat:session:";

    /**
     * 生成唯一SessionId
     */
    public String generateSessionId() {
        return "chat_" + UUID.randomUUID().toString().replace("-", "");
    }

    /**
     * 保存会话上下文到Redis
     */
    public void saveSessionContext(SessionContext context) {
        try {
            String key = SESSION_KEY_PREFIX + context.getSessionId();
            String json = JSON.toJSONString(context);
            redisTemplate.opsForValue().set(key, json, expireMinutes, TimeUnit.MINUTES);
        } catch (Exception e) {
            log.error("保存会话上下文失败", e);
            throw new RuntimeException("会话存储异常");
        }
    }

    /**
     * 获取会话上下文（不存在则创建新会话）
     */
    public SessionContext getSessionContext(String sessionId) {
        // 未传SessionId，创建新会话
        if (!StringUtils.hasText(sessionId)) {
            String newSessionId = generateSessionId();
            SessionContext newContext = new SessionContext(newSessionId);
            saveSessionContext(newContext);
            return newContext;
        }

        // 从Redis获取
        String key = SESSION_KEY_PREFIX + sessionId;
        String json = redisTemplate.opsForValue().get(key);

        // 会话不存在/过期，创建新会话
        if (json == null) {
            SessionContext newContext = new SessionContext(sessionId);
            saveSessionContext(newContext);
            return newContext;
        }

        // 反序列化并重置过期时间
        try {
            SessionContext context = JSON.parseObject(json, SessionContext.class);
            redisTemplate.expire(key, expireMinutes, TimeUnit.MINUTES);
            return context;
        } catch (Exception e) {
            log.error("解析会话上下文失败", e);
            SessionContext newContext = new SessionContext(sessionId);
            saveSessionContext(newContext);
            return newContext;
        }
    }

    /**
     * 清空会话上下文
     */
    public void clearSessionContext(String sessionId) {
        if (StringUtils.hasText(sessionId)) {
            String key = SESSION_KEY_PREFIX + sessionId;
            redisTemplate.delete(key);
        }
    }
}
